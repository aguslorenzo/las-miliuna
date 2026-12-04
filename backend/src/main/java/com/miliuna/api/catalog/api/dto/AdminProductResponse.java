package com.miliuna.api.catalog.api.dto;

import com.miliuna.api.catalog.domain.ChannelVisibility;
import com.miliuna.api.catalog.domain.ImageStatus;
import com.miliuna.api.catalog.domain.Product;
import com.miliuna.api.catalog.domain.StockSemaphore;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record AdminProductResponse(
        UUID id,
        UUID storeId,
        UUID merchantId,
        String merchantBrandName,
        String merchantSkuPrefix,
        UUID categoryId,
        String categoryName,
        String sku,
        String name,
        String description,
        BigDecimal unitPrice,
        int initialQuantity,
        int stockAvailable,
        int stockReserved,
        int lowStockThreshold,
        StockSemaphore stockSemaphore,
        ChannelVisibility channelVisibility,
        String imageUrl,
        ImageStatus imageStatus,
        boolean isActive,
        Long version,
        Instant createdAt,
        Instant updatedAt
) {

    public static AdminProductResponse from(
            Product product,
            String merchantBrandName,
            String merchantSkuPrefix,
            String categoryName
    ) {
        return new AdminProductResponse(
                product.getId(),
                product.getStoreId(),
                product.getMerchantId(),
                merchantBrandName,
                merchantSkuPrefix,
                product.getCategoryId(),
                categoryName,
                product.getSku(),
                product.getName(),
                product.getDescription(),
                product.getUnitPrice(),
                product.getInitialQuantity(),
                product.getStockAvailable(),
                product.getStockReserved(),
                product.getLowStockThreshold(),
                StockSemaphore.calculate(product.getStockAvailable(), product.getLowStockThreshold()),
                product.getChannelVisibility(),
                product.getImageUrl(),
                product.getImageStatus(),
                product.isActive(),
                product.getVersion(),
                product.getCreatedAt(),
                product.getUpdatedAt()
        );
    }
}
