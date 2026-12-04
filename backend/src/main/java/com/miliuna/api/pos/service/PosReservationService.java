package com.miliuna.api.pos.service;

import com.miliuna.api.catalog.domain.ChannelVisibility;
import com.miliuna.api.catalog.domain.Product;
import com.miliuna.api.catalog.domain.ProductRepository;
import com.miliuna.api.common.context.StoreContextResolver;
import com.miliuna.api.common.exception.BusinessConflictException;
import com.miliuna.api.common.exception.ResourceNotFoundException;
import com.miliuna.api.order.domain.FulfillmentType;
import com.miliuna.api.order.domain.Order;
import com.miliuna.api.order.domain.OrderChannel;
import com.miliuna.api.order.domain.OrderItem;
import com.miliuna.api.order.domain.OrderItemRepository;
import com.miliuna.api.order.domain.OrderRepository;
import com.miliuna.api.order.domain.OrderStatus;
import com.miliuna.api.order.service.OrderNumberGenerator;
import com.miliuna.api.order.service.OrderPricingService;
import com.miliuna.api.pos.api.dto.CreatePosReservationRequest;
import com.miliuna.api.pos.api.dto.PosLineItemRequest;
import com.miliuna.api.pos.api.dto.PosOrderResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class PosReservationService {

    private final StoreContextResolver storeContextResolver;
    private final ProductRepository productRepository;
    private final OrderPricingService orderPricingService;
    private final OrderNumberGenerator orderNumberGenerator;
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;

    public PosReservationService(
            StoreContextResolver storeContextResolver,
            ProductRepository productRepository,
            OrderPricingService orderPricingService,
            OrderNumberGenerator orderNumberGenerator,
            OrderRepository orderRepository,
            OrderItemRepository orderItemRepository
    ) {
        this.storeContextResolver = storeContextResolver;
        this.productRepository = productRepository;
        this.orderPricingService = orderPricingService;
        this.orderNumberGenerator = orderNumberGenerator;
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
    }

    @Transactional
    public PosOrderResponse createReservation(CreatePosReservationRequest request) {
        String igHandle = trimToNull(request.customerIgHandle());
        String customerName = trimToNull(request.customerName());
        if (igHandle == null && customerName == null) {
            throw new IllegalArgumentException(
                    "Debés indicar al menos el usuario de Instagram (customerIgHandle) o el nombre del cliente (customerName)."
            );
        }

        UUID storeId = storeContextResolver.resolveAdminStoreId();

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
                                + ") es exclusivo para venta online (WEB_ONLY) y no puede reservarse desde POS / IG Live."
                );
            }
            if (product.getStockAvailable() < requestedQty) {
                throw new BusinessConflictException(
                        "No hay stock suficiente para reservar el producto '" + product.getName() + "' (SKU: " + product.getSku()
                                + "). Disponible: " + product.getStockAvailable() + ", solicitado: " + requestedQty + "."
                );
            }
        }

        // Move stock_available -> stock_reserved (no ledger impact yet)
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

        String orderNumber = orderNumberGenerator.generateUniqueOrderNumber(storeId, OrderNumberGenerator.PREFIX_IG_LIVE);

        Order order = new Order();
        order.setStoreId(storeId);
        order.setOrderNumber(orderNumber);
        order.setChannel(OrderChannel.ONLINE_IG_LIVE);
        order.setStatus(OrderStatus.RESERVED_IG_LIVE);
        order.setPaymentMethod(null);
        order.setFulfillmentType(FulfillmentType.STORE_PICKUP);
        order.setCustomerInstagram(igHandle);
        order.setCustomerName(customerName);
        order.setCustomerPhone(trimToNull(request.customerPhone()));
        order.setSubtotalAmount(priced.subtotalAmount());
        order.setShippingAmount(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        order.setDiscountAmount(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        order.setTotalAmount(priced.subtotalAmount());
        order.setReservationExpiresAt(request.reservationExpiresAt());
        order.setNotes(trimToNull(request.notes()));

        Order savedOrder = orderRepository.saveAndFlush(order);

        List<OrderItem> orderItems = priced.items();
        for (OrderItem item : orderItems) {
            item.setOrderId(savedOrder.getId());
        }
        List<OrderItem> savedItems = orderItemRepository.saveAllAndFlush(orderItems);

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
