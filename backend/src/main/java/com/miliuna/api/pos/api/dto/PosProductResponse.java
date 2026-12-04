package com.miliuna.api.pos.api.dto;

import com.miliuna.api.catalog.domain.Product;
import com.miliuna.api.catalog.domain.StockSemaphore;

import java.math.BigDecimal;
import java.util.UUID;

public record PosProductResponse(
        UUID id,
        String sku,
        String name,
        UUID merchantId,
        String merchantName,
        BigDecimal unitPrice,
        int stockAvailable,
        int stockReserved,
        StockSemaphore stockSemaphore,
        String imageUrl
) {

    public static PosProductResponse from(Product product, String merchantName) {
        return new PosProductResponse(
                product.getId(),
                product.getSku(),
                product.getName(),
                product.getMerchantId(),
                merchantName,
                product.getUnitPrice(),
                product.getStockAvailable(),
                product.getStockReserved(),
                StockSemaphore.calculate(product.getStockAvailable(), product.getLowStockThreshold()),
                product.getImageUrl()
        );
    }
}
