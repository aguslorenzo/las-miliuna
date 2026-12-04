package com.miliuna.api.order.api.dto;

import com.miliuna.api.order.domain.FulfillmentType;
import com.miliuna.api.order.domain.Order;
import com.miliuna.api.order.domain.OrderChannel;
import com.miliuna.api.order.domain.OrderStatus;
import com.miliuna.api.order.domain.PaymentMethod;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record AdminOrderSummaryResponse(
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
        BigDecimal shippingAmount,
        BigDecimal totalAmount,
        Instant reservationExpiresAt,
        boolean isReservationOverdue,
        Instant paidAt,
        Instant createdAt
) {

    public static AdminOrderSummaryResponse from(Order order, Instant now) {
        return new AdminOrderSummaryResponse(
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
                order.getShippingAmount(),
                order.getTotalAmount(),
                order.getReservationExpiresAt(),
                isOverdue(order, now),
                order.getPaidAt(),
                order.getCreatedAt()
        );
    }

    public static boolean isOverdue(Order order, Instant now) {
        return order.getStatus() == OrderStatus.RESERVED_IG_LIVE
                && order.getReservationExpiresAt() != null
                && now.isAfter(order.getReservationExpiresAt());
    }
}
