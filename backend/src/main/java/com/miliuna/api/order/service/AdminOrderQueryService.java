package com.miliuna.api.order.service;

import com.miliuna.api.common.context.StoreContextResolver;
import com.miliuna.api.common.exception.ResourceNotFoundException;
import com.miliuna.api.order.api.dto.AdminOrderDetailResponse;
import com.miliuna.api.order.api.dto.AdminOrderSummaryResponse;
import com.miliuna.api.order.domain.Order;
import com.miliuna.api.order.domain.OrderChannel;
import com.miliuna.api.order.domain.OrderItem;
import com.miliuna.api.order.domain.OrderItemRepository;
import com.miliuna.api.order.domain.OrderRepository;
import com.miliuna.api.order.domain.OrderSpecifications;
import com.miliuna.api.order.domain.OrderStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class AdminOrderQueryService {

    private final StoreContextResolver storeContextResolver;
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;

    public AdminOrderQueryService(
            StoreContextResolver storeContextResolver,
            OrderRepository orderRepository,
            OrderItemRepository orderItemRepository
    ) {
        this.storeContextResolver = storeContextResolver;
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
    }

    @Transactional(readOnly = true)
    public Page<AdminOrderSummaryResponse> listOrders(
            OrderChannel channel,
            OrderStatus status,
            String q,
            Instant from,
            Instant to,
            Pageable pageable
    ) {
        UUID storeId = storeContextResolver.resolveAdminStoreId();
        Instant now = Instant.now();

        return orderRepository.findAll(
                OrderSpecifications.forAdminInbox(storeId, channel, status, q, from, to),
                pageable
        ).map(order -> AdminOrderSummaryResponse.from(order, now));
    }

    @Transactional(readOnly = true)
    public AdminOrderDetailResponse getOrderDetail(UUID orderId) {
        UUID storeId = storeContextResolver.resolveAdminStoreId();
        Order order = orderRepository.findByIdAndStoreId(orderId, storeId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No se encontró la orden con identificador: " + orderId
                ));

        List<OrderItem> items = orderItemRepository.findByOrderIdOrderByCreatedAtAsc(order.getId());
        return AdminOrderDetailResponse.from(order, items, Instant.now());
    }
}
