package com.miliuna.api.pos.api.dto;

import com.miliuna.api.order.domain.FulfillmentType;
import com.miliuna.api.order.domain.Order;
import com.miliuna.api.order.domain.OrderChannel;
import com.miliuna.api.order.domain.OrderItem;
import com.miliuna.api.order.domain.OrderStatus;
import com.miliuna.api.order.domain.PaymentMethod;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record PosOrderResponse(
        UUID id,
        String orderNumber,
        OrderChannel channel,
        OrderStatus status,
        PaymentMethod paymentMethod,
        FulfillmentType fulfillmentType,
        String customerName,
        String customerPhone,
        String customerIgHandle,
        BigDecimal subtotalAmount,
        BigDecimal totalAmount,
        Instant reservationExpiresAt,
        Instant paidAt,
        String notes,
        Instant createdAt,
        List<PosOrderItemResponse> items
) {

    public static PosOrderResponse from(Order order, List<OrderItem> items) {
        return new PosOrderResponse(
                order.getId(),
                order.getOrderNumber(),
                order.getChannel(),
                order.getStatus(),
                order.getPaymentMethod(),
                order.getFulfillmentType(),
                order.getCustomerName(),
                order.getCustomerPhone(),
                order.getCustomerInstagram(),
                order.getSubtotalAmount(),
                order.getTotalAmount(),
                order.getReservationExpiresAt(),
                order.getPaidAt(),
                order.getNotes(),
                order.getCreatedAt(),
                items.stream().map(PosOrderItemResponse::from).toList()
        );
    }
}
