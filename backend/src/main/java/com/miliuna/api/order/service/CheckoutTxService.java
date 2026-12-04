package com.miliuna.api.order.service;

import com.miliuna.api.catalog.domain.ChannelVisibility;
import com.miliuna.api.catalog.domain.Product;
import com.miliuna.api.catalog.domain.ProductRepository;
import com.miliuna.api.common.exception.BusinessConflictException;
import com.miliuna.api.common.exception.ResourceNotFoundException;
import com.miliuna.api.order.api.dto.CheckoutItemRequest;
import com.miliuna.api.order.api.dto.CheckoutRequest;
import com.miliuna.api.order.api.dto.CheckoutShippingAddressDto;
import com.miliuna.api.order.config.CheckoutProperties;
import com.miliuna.api.order.domain.FulfillmentType;
import com.miliuna.api.order.domain.Order;
import com.miliuna.api.order.domain.OrderChannel;
import com.miliuna.api.order.domain.OrderItem;
import com.miliuna.api.order.domain.OrderItemRepository;
import com.miliuna.api.order.domain.OrderRepository;
import com.miliuna.api.order.domain.OrderStatus;
import com.miliuna.api.order.domain.PaymentMethod;
import com.miliuna.api.order.gateway.CreatePreferenceCommand;
import com.miliuna.api.store.api.dto.ShippingEstimateResponse;
import com.miliuna.api.store.service.ShippingZoneService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class CheckoutTxService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final ProductRepository productRepository;
    private final OrderPricingService orderPricingService;
    private final OrderNumberGenerator orderNumberGenerator;
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final ShippingZoneService shippingZoneService;
    private final CheckoutProperties checkoutProperties;

    public CheckoutTxService(
            ProductRepository productRepository,
            OrderPricingService orderPricingService,
            OrderNumberGenerator orderNumberGenerator,
            OrderRepository orderRepository,
            OrderItemRepository orderItemRepository,
            ShippingZoneService shippingZoneService,
            CheckoutProperties checkoutProperties
    ) {
        this.productRepository = productRepository;
        this.orderPricingService = orderPricingService;
        this.orderNumberGenerator = orderNumberGenerator;
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.shippingZoneService = shippingZoneService;
        this.checkoutProperties = checkoutProperties;
    }

    public record ReservedOrderContext(
            UUID orderId,
            String orderNumber,
            OrderStatus status,
            String publicAccessToken,
            Instant createdAt,
            Instant reservationExpiresAt,
            FulfillmentType fulfillmentType,
            BigDecimal subtotalAmount,
            BigDecimal totalAmount,
            BigDecimal shippingEstimateAmount,
            String shippingEstimateLabel,
            List<CreatePreferenceCommand.PreferenceItem> preferenceItems
    ) {
    }

    @Transactional
    public ReservedOrderContext reserveStockAndCreatePendingOrder(UUID storeId, CheckoutRequest request) {
        if (request.fulfillmentType() == FulfillmentType.SHIPPING) {
            CheckoutShippingAddressDto addr = request.shippingAddress();
            if (addr == null || addr.zipCode() == null || addr.zipCode().isBlank()) {
                throw new IllegalArgumentException("El código postal es obligatorio cuando se selecciona envío a domicilio.");
            }
        }

        // 1. Aggregate quantities deterministically sorted by Product UUID ASC to prevent deadlocks
        Map<UUID, Integer> requestedQuantitiesByProductId = new TreeMap<>();
        for (CheckoutItemRequest item : request.items()) {
            requestedQuantitiesByProductId.merge(item.productId(), item.quantity(), Integer::sum);
        }

        List<Product> lockedProducts = productRepository.findAllByStoreIdAndIdInOrderByIdAscForUpdate(
                storeId,
                requestedQuantitiesByProductId.keySet()
        );

        Map<UUID, Product> productMap = lockedProducts.stream()
                .collect(Collectors.toMap(Product::getId, Function.identity()));

        for (UUID requestedId : requestedQuantitiesByProductId.keySet()) {
            Product product = productMap.get(requestedId);
            if (product == null || !product.isActive()) {
                throw new ResourceNotFoundException(
                        "El producto con identificador " + requestedId + " no existe o no se encuentra disponible."
                );
            }
            if (product.getChannelVisibility() == ChannelVisibility.POS_ONLY) {
                throw new BusinessConflictException(
                        "El producto '" + product.getName() + "' solo está disponible para compra presencial en el local."
                );
            }
            int requestedQty = requestedQuantitiesByProductId.get(requestedId);
            if (product.getStockAvailable() < requestedQty) {
                throw new BusinessConflictException(
                        "No hay stock suficiente para el producto '" + product.getName() + "' (SKU: " + product.getSku()
                                + "). Disponible: " + product.getStockAvailable() + ", solicitado: " + requestedQty + "."
                );
            }
        }

        // 2. Move stock_available -> stock_reserved and compute snapshots via shared pricing service
        for (Map.Entry<UUID, Integer> entry : requestedQuantitiesByProductId.entrySet()) {
            Product product = productMap.get(entry.getKey());
            int qty = entry.getValue();
            product.setStockAvailable(product.getStockAvailable() - qty);
            product.setStockReserved(product.getStockReserved() + qty);
        }
        productRepository.saveAllAndFlush(lockedProducts);

        OrderPricingService.PricedOrderItems priced = orderPricingService.buildPricedOrderItems(
                storeId,
                requestedQuantitiesByProductId,
                productMap
        );
        BigDecimal subtotalAmount = priced.subtotalAmount();
        List<OrderItem> orderItems = priced.items();
        List<CreatePreferenceCommand.PreferenceItem> preferenceItems = orderItems.stream()
                .map(item -> new CreatePreferenceCommand.PreferenceItem(
                        item.getSkuSnapshot(),
                        item.getProductNameSnapshot(),
                        item.getQuantity(),
                        item.getUnitPriceSnapshot()
                ))
                .toList();

        // 4. Informative shipping estimation (NEVER added to totalAmount)
        UUID shippingZoneId = null;
        BigDecimal informativeShippingAmount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        String shippingEstimateLabel = "Retiro en el local físico (sin costo de envío)";

        if (request.fulfillmentType() == FulfillmentType.SHIPPING) {
            ShippingEstimateResponse estimate = shippingZoneService.estimateForStore(
                    storeId,
                    request.shippingAddress().zipCode()
            );
            shippingEstimateLabel = estimate.label();
            if (estimate.matched() && estimate.estimatedPrice() != null) {
                shippingZoneId = estimate.zoneId();
                informativeShippingAmount = estimate.estimatedPrice().setScale(2, RoundingMode.HALF_UP);
            }
        }

        // Strict accounting rule: total_amount == subtotal_amount
        BigDecimal totalAmount = subtotalAmount;

        Instant now = Instant.now();
        Instant expiresAt = now.plus(checkoutProperties.getReservationTtlMinutes(), ChronoUnit.MINUTES);
        String orderNumber = orderNumberGenerator.generateUniqueOrderNumber(storeId, OrderNumberGenerator.PREFIX_WEB);
        String publicAccessToken = generatePublicAccessToken();

        Order order = new Order();
        order.setStoreId(storeId);
        order.setOrderNumber(orderNumber);
        order.setChannel(OrderChannel.WEB);
        order.setStatus(OrderStatus.PENDING_PAYMENT);
        order.setPaymentMethod(PaymentMethod.MERCADOPAGO);
        order.setFulfillmentType(request.fulfillmentType());
        order.setShippingZoneId(shippingZoneId);
        order.setCustomerName(request.customerName().trim());
        order.setCustomerPhone(request.customerPhone().trim());
        order.setCustomerEmail(request.customerEmail() != null ? request.customerEmail().trim() : null);
        order.setShippingAddress(toShippingAddressMap(request.shippingAddress(), shippingEstimateLabel));
        order.setSubtotalAmount(subtotalAmount);
        order.setShippingAmount(informativeShippingAmount);
        order.setDiscountAmount(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        order.setTotalAmount(totalAmount);
        order.setReservationExpiresAt(expiresAt);
        order.setPublicAccessToken(publicAccessToken);
        order.setNotes(request.notes());

        Order savedOrder = orderRepository.saveAndFlush(order);

        for (OrderItem item : orderItems) {
            item.setOrderId(savedOrder.getId());
        }
        orderItemRepository.saveAllAndFlush(orderItems);

        return new ReservedOrderContext(
                savedOrder.getId(),
                savedOrder.getOrderNumber(),
                savedOrder.getStatus(),
                savedOrder.getPublicAccessToken(),
                savedOrder.getCreatedAt(),
                savedOrder.getReservationExpiresAt(),
                savedOrder.getFulfillmentType(),
                savedOrder.getSubtotalAmount(),
                savedOrder.getTotalAmount(),
                savedOrder.getShippingAmount(),
                shippingEstimateLabel,
                preferenceItems
        );
    }

    @Transactional
    public void attachPreferenceId(UUID orderId, String preferenceId) {
        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("No se encontró la orden con ID: " + orderId));
        order.setMpPreferenceId(preferenceId);
        orderRepository.saveAndFlush(order);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void compensateFailedCheckout(UUID orderId, String failureReason) {
        Order order = orderRepository.findByIdForUpdate(orderId).orElse(null);
        if (order == null || order.getStatus() != OrderStatus.PENDING_PAYMENT) {
            return;
        }

        List<OrderItem> items = orderItemRepository.findByOrderIdOrderByCreatedAtAsc(orderId);
        Map<UUID, Integer> quantitiesByProduct = new TreeMap<>();
        for (OrderItem item : items) {
            quantitiesByProduct.merge(item.getProductId(), item.getQuantity(), Integer::sum);
        }

        if (!quantitiesByProduct.isEmpty()) {
            List<Product> lockedProducts = productRepository.findAllByStoreIdAndIdInOrderByIdAscForUpdate(
                    order.getStoreId(),
                    quantitiesByProduct.keySet()
            );
            for (Product product : lockedProducts) {
                int qty = quantitiesByProduct.getOrDefault(product.getId(), 0);
                int releaseQty = Math.min(product.getStockReserved(), qty);
                product.setStockReserved(product.getStockReserved() - releaseQty);
                product.setStockAvailable(product.getStockAvailable() + releaseQty);
            }
            productRepository.saveAllAndFlush(lockedProducts);
        }

        order.setStatus(OrderStatus.CANCELLED);
        String existingNotes = order.getNotes() != null ? order.getNotes() + " | " : "";
        order.setNotes(existingNotes + "Cancelada automáticamente por fallo al crear preferencia en MercadoPago: " + failureReason);
        orderRepository.saveAndFlush(order);
    }

    private String generatePublicAccessToken() {
        byte[] bytes = new byte[24];
        SECURE_RANDOM.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    private Map<String, Object> toShippingAddressMap(CheckoutShippingAddressDto dto, String shippingEstimateLabel) {
        if (dto == null) {
            return null;
        }
        Map<String, Object> map = new LinkedHashMap<>();
        if (dto.street() != null && !dto.street().isBlank()) {
            map.put("street", dto.street().trim());
        }
        if (dto.city() != null && !dto.city().isBlank()) {
            map.put("city", dto.city().trim());
        }
        if (dto.province() != null && !dto.province().isBlank()) {
            map.put("province", dto.province().trim());
        }
        if (dto.zipCode() != null && !dto.zipCode().isBlank()) {
            map.put("zipCode", dto.zipCode().trim());
        }
        if (dto.notes() != null && !dto.notes().isBlank()) {
            map.put("notes", dto.notes().trim());
        }
        if (shippingEstimateLabel != null) {
            map.put("shippingEstimateLabel", shippingEstimateLabel);
        }
        return map;
    }
}
