package com.miliuna.api.order.api.dto;

import com.miliuna.api.order.domain.FulfillmentType;
import com.miliuna.api.order.domain.OrderStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record CheckoutResponse(
        UUID orderId,
        String orderNumber,
        OrderStatus status,
        String publicAccessToken,
        String preferenceId,
        String checkoutUrl,
        Instant reservationExpiresAt,
        FulfillmentType fulfillmentType,
        BigDecimal subtotalAmount,
        BigDecimal totalAmount,
        BigDecimal shippingEstimateAmount,
        String shippingEstimateLabel
) {
}
