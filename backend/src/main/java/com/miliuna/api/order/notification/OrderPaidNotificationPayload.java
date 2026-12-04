package com.miliuna.api.order.notification;

import com.miliuna.api.order.domain.FulfillmentType;
import com.miliuna.api.order.domain.OrderStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record OrderPaidNotificationPayload(
        UUID orderId,
        UUID storeId,
        String orderNumber,
        OrderStatus status,
        String mpPaymentId,
        FulfillmentType fulfillmentType,
        BigDecimal subtotalAmount,
        BigDecimal shippingEstimateAmount,
        BigDecimal totalAmount,
        String customerName,
        String customerPhone,
        String customerEmail,
        Instant paidAt,
        List<ItemSnapshot> items
) {
    public record ItemSnapshot(
            String sku,
            String productName,
            int quantity,
            BigDecimal unitPrice,
            BigDecimal subtotalAmount
    ) {
    }
}
