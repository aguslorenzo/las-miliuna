package com.miliuna.api.order.api.dto;

import com.miliuna.api.order.domain.FulfillmentType;
import com.miliuna.api.order.domain.OrderStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record PublicOrderStatusResponse(
        UUID orderId,
        String orderNumber,
        OrderStatus status,
        String mpPaymentId,
        String mpPaymentStatus,
        String mpPaymentStatusDetail,
        String checkoutUrl,
        FulfillmentType fulfillmentType,
        BigDecimal subtotalAmount,
        BigDecimal shippingEstimateAmount,
        BigDecimal totalAmount,
        String deliverySummary,
        Instant reservationExpiresAt,
        Instant paidAt,
        Instant createdAt,
        List<PublicOrderItemResponse> items,
        String whatsappUrl
) {
}
