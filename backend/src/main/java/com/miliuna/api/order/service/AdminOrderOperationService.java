package com.miliuna.api.order.service;

import com.miliuna.api.catalog.domain.Product;
import com.miliuna.api.catalog.domain.ProductRepository;
import com.miliuna.api.common.context.StoreContextResolver;
import com.miliuna.api.common.exception.BusinessConflictException;
import com.miliuna.api.common.exception.ResourceNotFoundException;
import com.miliuna.api.ledger.service.MerchantLedgerService;
import com.miliuna.api.order.api.dto.AdminOrderDetailResponse;
import com.miliuna.api.order.api.dto.CancelOrderRequest;
import com.miliuna.api.order.api.dto.ConfirmOrderPaymentRequest;
import com.miliuna.api.order.api.dto.UpdateOrderStatusRequest;
import com.miliuna.api.order.domain.FulfillmentType;
import com.miliuna.api.order.domain.Order;
import com.miliuna.api.order.domain.OrderChannel;
import com.miliuna.api.order.domain.OrderItem;
import com.miliuna.api.order.domain.OrderItemRepository;
import com.miliuna.api.order.domain.OrderRepository;
import com.miliuna.api.order.domain.OrderStatus;
import com.miliuna.api.order.domain.PaymentMethod;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

@Service
public class AdminOrderOperationService {

    private static final Set<PaymentMethod> ALLOWED_POS_PAYMENT_METHODS = EnumSet.of(
            PaymentMethod.CASH,
            PaymentMethod.CARD,
            PaymentMethod.TRANSFER_QR
    );

    private static final Map<OrderStatus, Set<OrderStatus>> ALLOWED_STATUS_TRANSITIONS = buildTransitionTable();

    private final StoreContextResolver storeContextResolver;
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final ProductRepository productRepository;
    private final MerchantLedgerService merchantLedgerService;

    public AdminOrderOperationService(
            StoreContextResolver storeContextResolver,
            OrderRepository orderRepository,
            OrderItemRepository orderItemRepository,
            ProductRepository productRepository,
            MerchantLedgerService merchantLedgerService
    ) {
        this.storeContextResolver = storeContextResolver;
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.productRepository = productRepository;
        this.merchantLedgerService = merchantLedgerService;
    }

    @Transactional
    public AdminOrderDetailResponse confirmPayment(UUID orderId, ConfirmOrderPaymentRequest request) {
        if (!ALLOWED_POS_PAYMENT_METHODS.contains(request.paymentMethod())) {
            throw new IllegalArgumentException(
                    "El método de pago '" + request.paymentMethod() + "' no está permitido para confirmar reservas. Usá CASH, CARD o TRANSFER_QR."
            );
        }
        if (request.immediatePickup() && request.fulfillmentType() != FulfillmentType.STORE_PICKUP) {
            throw new IllegalArgumentException(
                    "El retiro inmediato (immediatePickup) solo es válido cuando fulfillmentType es STORE_PICKUP."
            );
        }

        UUID storeId = storeContextResolver.resolveAdminStoreId();
        UUID actorUserId = storeContextResolver.resolveAdminUserId();

        Order order = orderRepository.findByIdAndStoreIdForUpdate(orderId, storeId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No se encontró la orden con identificador: " + orderId
                ));

        if (order.getStatus() != OrderStatus.RESERVED_IG_LIVE) {
            throw new BusinessConflictException(
                    "Solo se puede confirmar el cobro de órdenes en estado RESERVED_IG_LIVE. Estado actual: " + order.getStatus() + "."
            );
        }

        List<OrderItem> items = orderItemRepository.findByOrderIdOrderByCreatedAtAsc(order.getId());
        Map<UUID, Integer> quantitiesByProduct = aggregateQuantitiesSorted(items);

        if (!quantitiesByProduct.isEmpty()) {
            List<Product> lockedProducts = productRepository.findAllByStoreIdAndIdInOrderByIdAscForUpdate(
                    storeId,
                    quantitiesByProduct.keySet()
            );
            for (Product product : lockedProducts) {
                int qty = quantitiesByProduct.getOrDefault(product.getId(), 0);
                int newReserved = Math.max(0, product.getStockReserved() - qty);
                product.setStockReserved(newReserved);
            }
            productRepository.saveAllAndFlush(lockedProducts);
        }

        Instant now = Instant.now();
        OrderStatus targetStatus = (request.immediatePickup() && request.fulfillmentType() == FulfillmentType.STORE_PICKUP)
                ? OrderStatus.COMPLETED
                : OrderStatus.PAID_PENDING_DISPATCH;

        order.setPaymentMethod(request.paymentMethod());
        order.setFulfillmentType(request.fulfillmentType());
        order.setPaidAt(now);
        order.setStatus(targetStatus);
        Order savedOrder = orderRepository.saveAndFlush(order);

        String descriptionPrefix = "Venta IG Live #" + savedOrder.getOrderNumber()
                + " (" + savedOrder.getPaymentMethod();
        merchantLedgerService.creditSaleForOrder(savedOrder, items, actorUserId, descriptionPrefix);

        return AdminOrderDetailResponse.from(savedOrder, items, now);
    }

    @Transactional
    public AdminOrderDetailResponse updateStatus(UUID orderId, UpdateOrderStatusRequest request) {
        UUID storeId = storeContextResolver.resolveAdminStoreId();

        Order order = orderRepository.findByIdAndStoreIdForUpdate(orderId, storeId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No se encontró la orden con identificador: " + orderId
                ));

        OrderStatus currentStatus = order.getStatus();
        OrderStatus targetStatus = request.status();

        Set<OrderStatus> allowedTargets = ALLOWED_STATUS_TRANSITIONS.getOrDefault(currentStatus, Set.of());
        if (!allowedTargets.contains(targetStatus)) {
            throw new BusinessConflictException(
                    "No se permite cambiar el estado de la orden de " + currentStatus + " a " + targetStatus + "."
            );
        }

        order.setStatus(targetStatus);
        if (request.notes() != null && !request.notes().isBlank()) {
            appendOrderNote(order, request.notes().trim());
        }

        Order savedOrder = orderRepository.saveAndFlush(order);
        List<OrderItem> items = orderItemRepository.findByOrderIdOrderByCreatedAtAsc(savedOrder.getId());
        return AdminOrderDetailResponse.from(savedOrder, items, Instant.now());
    }

    @Transactional
    public AdminOrderDetailResponse cancelOrder(UUID orderId, CancelOrderRequest request) {
        UUID storeId = storeContextResolver.resolveAdminStoreId();
        UUID actorUserId = storeContextResolver.resolveAdminUserId();
        String reason = (request != null && request.reason() != null && !request.reason().isBlank())
                ? request.reason().trim()
                : null;

        Order order = orderRepository.findByIdAndStoreIdForUpdate(orderId, storeId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No se encontró la orden con identificador: " + orderId
                ));

        OrderStatus currentStatus = order.getStatus();
        OrderChannel channel = order.getChannel();

        boolean isIgLiveReservation = currentStatus == OrderStatus.RESERVED_IG_LIVE;
        boolean isInStoreCompleted = channel == OrderChannel.IN_STORE && currentStatus == OrderStatus.COMPLETED;
        boolean isIgLivePaidPendingDispatch = channel == OrderChannel.ONLINE_IG_LIVE
                && currentStatus == OrderStatus.PAID_PENDING_DISPATCH;

        if (!isIgLiveReservation && !isInStoreCompleted && !isIgLivePaidPendingDispatch) {
            throw new BusinessConflictException(
                    "La orden #" + order.getOrderNumber() + " (canal " + channel + ", estado " + currentStatus
                            + ") no puede cancelarse por este endpoint."
            );
        }

        List<OrderItem> items = orderItemRepository.findByOrderIdOrderByCreatedAtAsc(order.getId());
        Map<UUID, Integer> quantitiesByProduct = aggregateQuantitiesSorted(items);

        if (!quantitiesByProduct.isEmpty()) {
            List<Product> lockedProducts = productRepository.findAllByStoreIdAndIdInOrderByIdAscForUpdate(
                    storeId,
                    quantitiesByProduct.keySet()
            );
            for (Product product : lockedProducts) {
                int qty = quantitiesByProduct.getOrDefault(product.getId(), 0);
                if (isIgLiveReservation) {
                    int releaseQty = Math.min(product.getStockReserved(), qty);
                    product.setStockReserved(product.getStockReserved() - releaseQty);
                    product.setStockAvailable(product.getStockAvailable() + releaseQty);
                } else {
                    product.setStockAvailable(product.getStockAvailable() + qty);
                }
            }
            productRepository.saveAllAndFlush(lockedProducts);
        }

        order.setStatus(OrderStatus.CANCELLED);
        String auditNote = reason != null
                ? "Cancelada por Admin: " + reason
                : "Cancelada por Admin.";
        appendOrderNote(order, auditNote);

        Order savedOrder = orderRepository.saveAndFlush(order);

        if (isInStoreCompleted || isIgLivePaidPendingDispatch) {
            merchantLedgerService.reverseSaleForOrder(savedOrder, items, actorUserId, reason);
        }

        return AdminOrderDetailResponse.from(savedOrder, items, Instant.now());
    }

    private Map<UUID, Integer> aggregateQuantitiesSorted(List<OrderItem> items) {
        Map<UUID, Integer> quantitiesByProduct = new TreeMap<>();
        for (OrderItem item : items) {
            quantitiesByProduct.merge(item.getProductId(), item.getQuantity(), Integer::sum);
        }
        return quantitiesByProduct;
    }

    private void appendOrderNote(Order order, String noteToAdd) {
        String existing = order.getNotes();
        if (existing == null || existing.isBlank()) {
            order.setNotes(noteToAdd);
        } else {
            order.setNotes(existing + " | " + noteToAdd);
        }
    }

    private static Map<OrderStatus, Set<OrderStatus>> buildTransitionTable() {
        Map<OrderStatus, Set<OrderStatus>> transitions = new EnumMap<>(OrderStatus.class);
        transitions.put(
                OrderStatus.PAID_PENDING_DISPATCH,
                EnumSet.of(OrderStatus.READY_FOR_PICKUP, OrderStatus.SHIPPED, OrderStatus.COMPLETED)
        );
        transitions.put(OrderStatus.READY_FOR_PICKUP, EnumSet.of(OrderStatus.COMPLETED));
        transitions.put(OrderStatus.SHIPPED, EnumSet.of(OrderStatus.COMPLETED));
        transitions.put(
                OrderStatus.PAID_STOCK_CONFLICT,
                EnumSet.of(OrderStatus.CANCELLED, OrderStatus.COMPLETED)
        );
        return transitions;
    }
}
