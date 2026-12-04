package com.miliuna.api.order.api.dto;

import com.miliuna.api.order.domain.OrderItem;

import java.math.BigDecimal;
import java.util.UUID;

public record PublicOrderItemResponse(
        UUID productId,
        String sku,
        String productName,
        int quantity,
        BigDecimal unitPrice,
        BigDecimal subtotalAmount
) {
    public static PublicOrderItemResponse from(OrderItem item) {
        return new PublicOrderItemResponse(
                item.getProductId(),
                item.getSkuSnapshot(),
                item.getProductNameSnapshot(),
                item.getQuantity(),
                item.getUnitPriceSnapshot(),
                item.getSubtotalAmount()
        );
    }
}
