package com.miliuna.api.pos.service;

import com.miliuna.api.catalog.domain.ChannelVisibility;
import com.miliuna.api.catalog.domain.Product;
import com.miliuna.api.catalog.domain.ProductRepository;
import com.miliuna.api.common.context.StoreContextResolver;
import com.miliuna.api.common.exception.BusinessConflictException;
import com.miliuna.api.common.exception.ResourceNotFoundException;
import com.miliuna.api.ledger.service.MerchantLedgerService;
import com.miliuna.api.order.domain.FulfillmentType;
import com.miliuna.api.order.domain.Order;
import com.miliuna.api.order.domain.OrderChannel;
import com.miliuna.api.order.domain.OrderItem;
import com.miliuna.api.order.domain.OrderItemRepository;
import com.miliuna.api.order.domain.OrderRepository;
import com.miliuna.api.order.domain.OrderStatus;
import com.miliuna.api.order.domain.PaymentMethod;
import com.miliuna.api.order.service.OrderNumberGenerator;
import com.miliuna.api.order.service.OrderPricingService;
import com.miliuna.api.pos.api.dto.CreatePosSaleRequest;
import com.miliuna.api.pos.api.dto.PosLineItemRequest;
import com.miliuna.api.pos.api.dto.PosOrderResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class PosSaleService {

    private static final Set<PaymentMethod> ALLOWED_POS_PAYMENT_METHODS = EnumSet.of(
            PaymentMethod.CASH,
            PaymentMethod.CARD,
            PaymentMethod.TRANSFER_QR
    );

    private final StoreContextResolver storeContextResolver;
    private final ProductRepository productRepository;
    private final OrderPricingService orderPricingService;
    private final OrderNumberGenerator orderNumberGenerator;
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final MerchantLedgerService merchantLedgerService;

    public PosSaleService(
            StoreContextResolver storeContextResolver,
            ProductRepository productRepository,
            OrderPricingService orderPricingService,
            OrderNumberGenerator orderNumberGenerator,
            OrderRepository orderRepository,
            OrderItemRepository orderItemRepository,
            MerchantLedgerService merchantLedgerService
    ) {
        this.storeContextResolver = storeContextResolver;
        this.productRepository = productRepository;
        this.orderPricingService = orderPricingService;
        this.orderNumberGenerator = orderNumberGenerator;
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.merchantLedgerService = merchantLedgerService;
    }

    @Transactional
    public PosOrderResponse createSale(CreatePosSaleRequest request) {
        if (!ALLOWED_POS_PAYMENT_METHODS.contains(request.paymentMethod())) {
            throw new IllegalArgumentException(
                    "El método de pago '" + request.paymentMethod() + "' no está permitido para ventas presenciales. Usá CASH, CARD o TRANSFER_QR."
            );
        }

        UUID storeId = storeContextResolver.resolveAdminStoreId();
        UUID actorUserId = storeContextResolver.resolveAdminUserId();

        // Consolidate duplicate productIds deterministically sorted by UUID ASC (anti-deadlock)
        Map<UUID, Integer> requestedQuantitiesByProductId = new TreeMap<>();
        for (PosLineItemRequest item : request.items()) {
            requestedQuantitiesByProductId.merge(item.productId(), item.quantity(), Integer::sum);
        }

        List<Product> lockedProducts = productRepository.findAllByStoreIdAndIdInOrderByIdAscForUpdate(
                storeId,
                requestedQuantitiesByProductId.keySet()
        );
        Map<UUID, Product> productMap = lockedProducts.stream()
                .collect(Collectors.toMap(Product::getId, Function.identity()));

        for (Map.Entry<UUID, Integer> entry : requestedQuantitiesByProductId.entrySet()) {
            UUID productId = entry.getKey();
            int requestedQty = entry.getValue();
            Product product = productMap.get(productId);

            if (product == null || !product.isActive()) {
                throw new ResourceNotFoundException(
                        "El producto con identificador " + productId + " no existe o no se encuentra activo en la tienda."
                );
            }
            if (product.getChannelVisibility() == ChannelVisibility.WEB_ONLY) {
                throw new BusinessConflictException(
                        "El producto '" + product.getName() + "' (SKU: " + product.getSku()
                                + ") es exclusivo para venta online (WEB_ONLY) y no puede venderse en caja POS."
                );
            }
            if (product.getStockAvailable() < requestedQty) {
                throw new BusinessConflictException(
                        "No hay stock suficiente para el producto '" + product.getName() + "' (SKU: " + product.getSku()
                                + "). Disponible: " + product.getStockAvailable() + ", solicitado: " + requestedQty + "."
                );
            }
        }

        // Deduct directly from stock_available
        for (Map.Entry<UUID, Integer> entry : requestedQuantitiesByProductId.entrySet()) {
            Product product = productMap.get(entry.getKey());
            product.setStockAvailable(product.getStockAvailable() - entry.getValue());
        }
        productRepository.saveAllAndFlush(lockedProducts);

        OrderPricingService.PricedOrderItems priced = orderPricingService.buildPricedOrderItems(
                storeId,
                requestedQuantitiesByProductId,
                productMap
        );

        Instant now = Instant.now();
        String orderNumber = orderNumberGenerator.generateUniqueOrderNumber(storeId, OrderNumberGenerator.PREFIX_POS);

        Order order = new Order();
        order.setStoreId(storeId);
        order.setOrderNumber(orderNumber);
        order.setChannel(OrderChannel.IN_STORE);
        order.setStatus(OrderStatus.COMPLETED);
        order.setPaymentMethod(request.paymentMethod());
        order.setFulfillmentType(FulfillmentType.STORE_PICKUP);
        order.setCustomerName(trimToNull(request.customerName()));
        order.setCustomerPhone(trimToNull(request.customerPhone()));
        order.setSubtotalAmount(priced.subtotalAmount());
        order.setShippingAmount(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        order.setDiscountAmount(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        order.setTotalAmount(priced.subtotalAmount());
        order.setPaidAt(now);
        order.setNotes(trimToNull(request.notes()));

        Order savedOrder = orderRepository.saveAndFlush(order);

        List<OrderItem> orderItems = priced.items();
        for (OrderItem item : orderItems) {
            item.setOrderId(savedOrder.getId());
        }
        List<OrderItem> savedItems = orderItemRepository.saveAllAndFlush(orderItems);

        String descriptionPrefix = "Venta POS #" + savedOrder.getOrderNumber()
                + " (" + savedOrder.getPaymentMethod();
        merchantLedgerService.creditSaleForOrder(savedOrder, savedItems, actorUserId, descriptionPrefix);

        return PosOrderResponse.from(savedOrder, savedItems);
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
