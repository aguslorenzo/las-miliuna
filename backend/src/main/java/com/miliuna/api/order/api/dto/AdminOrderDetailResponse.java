package com.miliuna.api.order.api.dto;

import com.miliuna.api.order.domain.FulfillmentType;
import com.miliuna.api.order.domain.Order;
import com.miliuna.api.order.domain.OrderChannel;
import com.miliuna.api.order.domain.OrderItem;
import com.miliuna.api.order.domain.OrderStatus;
import com.miliuna.api.order.domain.PaymentMethod;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record AdminOrderDetailResponse(
        UUID id,
        String orderNumber,
        OrderChannel channel,
        OrderStatus status,
        PaymentMethod paymentMethod,
        FulfillmentType fulfillmentType,
        UUID shippingZoneId,
        String customerName,
        String customerPhone,
        String customerEmail,
        String customerIgHandle,
        Map<String, Object> shippingAddress,
        BigDecimal subtotalAmount,
        BigDecimal shippingAmount,
        BigDecimal discountAmount,
        BigDecimal totalAmount,
        Instant reservationExpiresAt,
        boolean isReservationOverdue,
        String mpPreferenceId,
        String mpPaymentId,
        String mpPaymentStatus,
        String mpPaymentStatusDetail,
        String mpPaymentMethodId,
        String mpPaymentTypeId,
        Instant paidAt,
        String notes,
        Instant createdAt,
        Instant updatedAt,
        List<AdminOrderItemResponse> items
) {

    public static AdminOrderDetailResponse from(Order order, List<OrderItem> items, Instant now) {
        return new AdminOrderDetailResponse(
                order.getId(),
                order.getOrderNumber(),
                order.getChannel(),
                order.getStatus(),
                order.getPaymentMethod(),
                order.getFulfillmentType(),
                order.getShippingZoneId(),
                order.getCustomerName(),
                order.getCustomerPhone(),
                order.getCustomerEmail(),
                order.getCustomerInstagram(),
                order.getShippingAddress(),
                order.getSubtotalAmount(),
                order.getShippingAmount(),
                order.getDiscountAmount(),
                order.getTotalAmount(),
                order.getReservationExpiresAt(),
                AdminOrderSummaryResponse.isOverdue(order, now),
                order.getMpPreferenceId(),
                order.getMpPaymentId(),
                order.getMpPaymentStatus(),
                order.getMpPaymentStatusDetail(),
                order.getMpPaymentMethodId(),
                order.getMpPaymentTypeId(),
                order.getPaidAt(),
                order.getNotes(),
                order.getCreatedAt(),
                order.getUpdatedAt(),
                items.stream().map(AdminOrderItemResponse::from).toList()
        );
    }
}
