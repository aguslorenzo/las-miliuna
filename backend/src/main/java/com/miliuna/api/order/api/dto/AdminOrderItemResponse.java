package com.miliuna.api.order.api.dto;

import com.miliuna.api.order.domain.OrderItem;

import java.math.BigDecimal;
import java.util.UUID;

public record AdminOrderItemResponse(
        UUID id,
        UUID productId,
        UUID merchantId,
        String productName,
        String sku,
        int quantity,
        BigDecimal unitPrice,
        BigDecimal commissionPercentage,
        BigDecimal subtotalAmount,
        BigDecimal storeCommissionAmount,
        BigDecimal merchantEarningAmount
) {

    public static AdminOrderItemResponse from(OrderItem item) {
        return new AdminOrderItemResponse(
                item.getId(),
                item.getProductId(),
                item.getMerchantId(),
                item.getProductNameSnapshot(),
                item.getSkuSnapshot(),
                item.getQuantity(),
                item.getUnitPriceSnapshot(),
                item.getCommissionPercentageSnapshot(),
                item.getSubtotalAmount(),
                item.getStoreCommissionAmount(),
                item.getMerchantEarningAmount()
        );
    }
}
