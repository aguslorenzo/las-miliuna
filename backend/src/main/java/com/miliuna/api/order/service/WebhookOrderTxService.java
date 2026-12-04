package com.miliuna.api.order.service;

import com.miliuna.api.catalog.domain.Product;
import com.miliuna.api.catalog.domain.ProductRepository;
import com.miliuna.api.common.exception.ResourceNotFoundException;
import com.miliuna.api.ledger.service.MerchantLedgerService;
import com.miliuna.api.order.domain.Order;
import com.miliuna.api.order.domain.OrderItem;
import com.miliuna.api.order.domain.OrderItemRepository;
import com.miliuna.api.order.domain.OrderRepository;
import com.miliuna.api.order.domain.OrderStatus;
import com.miliuna.api.order.gateway.PaymentInfoResult;
import com.miliuna.api.order.notification.OrderPaidNotificationPayload;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class WebhookOrderTxService {

    private static final Logger log = LoggerFactory.getLogger(WebhookOrderTxService.class);

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final ProductRepository productRepository;
    private final MerchantLedgerService merchantLedgerService;

    public WebhookOrderTxService(
            OrderRepository orderRepository,
            OrderItemRepository orderItemRepository,
            ProductRepository productRepository,
            MerchantLedgerService merchantLedgerService
    ) {
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.productRepository = productRepository;
        this.merchantLedgerService = merchantLedgerService;
    }

    @Transactional
    public Optional<OrderPaidNotificationPayload> processVerifiedPayment(UUID orderId, PaymentInfoResult paymentInfo) {
        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("No se encontró la orden referenciada en el pago: " + orderId));

        String paymentId = paymentInfo.paymentId();
        String mpStatus = paymentInfo.status() != null ? paymentInfo.status().trim().toLowerCase() : "";

        // Strict idempotency check
        if (order.getStatus() == OrderStatus.PAID_PENDING_DISPATCH
                || order.getStatus() == OrderStatus.PAID_STOCK_CONFLICT
                || order.getStatus() == OrderStatus.PAID
                || order.getStatus() == OrderStatus.COMPLETED
                || order.getStatus() == OrderStatus.SHIPPED
                || order.getStatus() == OrderStatus.READY_FOR_PICKUP) {
            log.info("Webhook idempotency no-op: order {} is already in status {}", order.getOrderNumber(), order.getStatus());
            return Optional.empty();
        }

        if (order.getStatus() == OrderStatus.CANCELLED && paymentId.equals(order.getMpPaymentId())) {
            log.info("Webhook idempotency no-op: order {} was already cancelled by payment {}", order.getOrderNumber(), paymentId);
            return Optional.empty();
        }

        List<OrderItem> items = orderItemRepository.findByOrderIdOrderByCreatedAtAsc(order.getId());
        Map<UUID, Integer> quantitiesByProduct = new TreeMap<>();
        for (OrderItem item : items) {
            quantitiesByProduct.merge(item.getProductId(), item.getQuantity(), Integer::sum);
        }

        List<Product> lockedProducts = productRepository.findAllByStoreIdAndIdInOrderByIdAscForUpdate(
                order.getStoreId(),
                quantitiesByProduct.keySet()
        );
        Map<UUID, Product> productMap = lockedProducts.stream()
                .collect(Collectors.toMap(Product::getId, Function.identity()));

        if ("approved".equals(mpStatus)) {
            if (order.getStatus() == OrderStatus.PENDING_PAYMENT) {
                for (Map.Entry<UUID, Integer> entry : quantitiesByProduct.entrySet()) {
                    Product product = productMap.get(entry.getKey());
                    if (product != null) {
                        int qty = entry.getValue();
                        int newReserved = Math.max(0, product.getStockReserved() - qty);
                        product.setStockReserved(newReserved);
                    }
                }
                productRepository.saveAllAndFlush(lockedProducts);

                Instant paidAt = Instant.now();
                order.setMpPaymentId(paymentId);
                order.setPaidAt(paidAt);
                order.setStatus(OrderStatus.PAID_PENDING_DISPATCH);
                orderRepository.saveAndFlush(order);

                creditMerchantLedgerEntries(order, items);
                return Optional.of(toNotificationPayload(order, items));
            }

            if (order.getStatus() == OrderStatus.EXPIRED || order.getStatus() == OrderStatus.CANCELLED) {
                // Late Payment Handling (Order expired before webhook arrived)
                boolean allStockAvailable = true;
                for (Map.Entry<UUID, Integer> entry : quantitiesByProduct.entrySet()) {
                    Product product = productMap.get(entry.getKey());
                    if (product == null || product.getStockAvailable() < entry.getValue()) {
                        allStockAvailable = false;
                        break;
                    }
                }

                Instant paidAt = Instant.now();
                order.setMpPaymentId(paymentId);
                order.setPaidAt(paidAt);

                if (allStockAvailable) {
                    // Case 3A: Auto-recover by deducting from stock_available
                    for (Map.Entry<UUID, Integer> entry : quantitiesByProduct.entrySet()) {
                        Product product = productMap.get(entry.getKey());
                        product.setStockAvailable(product.getStockAvailable() - entry.getValue());
                    }
                    productRepository.saveAllAndFlush(lockedProducts);

                    order.setStatus(OrderStatus.PAID_PENDING_DISPATCH);
                    appendOrderNote(order, "Pago aprobado tardío auto-recuperado con stock disponible (MP #" + paymentId + ").");
                    orderRepository.saveAndFlush(order);

                    creditMerchantLedgerEntries(order, items);
                    return Optional.of(toNotificationPayload(order, items));
                } else {
                    // Case 3B: Stock was sold in the meantime -> PAID_STOCK_CONFLICT (do NOT deduct stock, do NOT credit ledger)
                    order.setStatus(OrderStatus.PAID_STOCK_CONFLICT);
                    appendOrderNote(
                            order,
                            "CONFLICTO DE STOCK EN PAGO TARDÍO: Pago aprobado en MercadoPago (MP #" + paymentId
                                    + ") tras expiración de reserva sin stock disponible. Coordinar cambio o devolución."
                    );
                    orderRepository.saveAndFlush(order);
                    return Optional.empty();
                }
            }
        } else if ("rejected".equals(mpStatus) || "cancelled".equals(mpStatus)) {
            if (order.getStatus() == OrderStatus.PENDING_PAYMENT) {
                for (Map.Entry<UUID, Integer> entry : quantitiesByProduct.entrySet()) {
                    Product product = productMap.get(entry.getKey());
                    if (product != null) {
                        int qty = entry.getValue();
                        int releaseQty = Math.min(product.getStockReserved(), qty);
                        product.setStockReserved(product.getStockReserved() - releaseQty);
                        product.setStockAvailable(product.getStockAvailable() + releaseQty);
                    }
                }
                productRepository.saveAllAndFlush(lockedProducts);

                order.setMpPaymentId(paymentId);
                order.setStatus(OrderStatus.CANCELLED);
                appendOrderNote(order, "Orden cancelada por pago " + mpStatus + " en MercadoPago (MP #" + paymentId + ").");
                orderRepository.saveAndFlush(order);
            }
        }

        return Optional.empty();
    }

    private void creditMerchantLedgerEntries(Order order, List<OrderItem> items) {
        String descriptionPrefix = "Venta Web #" + order.getOrderNumber() + " (MP #" + order.getMpPaymentId();
        merchantLedgerService.creditSaleForOrder(order, items, null, descriptionPrefix);
    }

    private void appendOrderNote(Order order, String noteToAdd) {
        String existing = order.getNotes();
        if (existing == null || existing.isBlank()) {
            order.setNotes(noteToAdd);
        } else {
            order.setNotes(existing + " | " + noteToAdd);
        }
    }

    private OrderPaidNotificationPayload toNotificationPayload(Order order, List<OrderItem> items) {
        List<OrderPaidNotificationPayload.ItemSnapshot> itemSnapshots = items.stream()
                .map(i -> new OrderPaidNotificationPayload.ItemSnapshot(
                        i.getSkuSnapshot(),
                        i.getProductNameSnapshot(),
                        i.getQuantity(),
                        i.getUnitPriceSnapshot(),
                        i.getSubtotalAmount()
                ))
                .toList();

        return new OrderPaidNotificationPayload(
                order.getId(),
                order.getStoreId(),
                order.getOrderNumber(),
                order.getStatus(),
                order.getMpPaymentId(),
                order.getFulfillmentType(),
                order.getSubtotalAmount(),
                order.getShippingAmount(),
                order.getTotalAmount(),
                order.getCustomerName(),
                order.getCustomerPhone(),
                order.getCustomerEmail(),
                order.getPaidAt(),
                itemSnapshots
        );
    }
}
