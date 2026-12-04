package com.miliuna.api.catalog.api.dto;

import com.miliuna.api.catalog.domain.Category;
import com.miliuna.api.catalog.domain.ImageStatus;
import com.miliuna.api.catalog.domain.Product;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PublicProductResponse(
        UUID id,
        UUID storeId,
        UUID merchantId,
        String merchantBrandName,
        String merchantSkuPrefix,
        UUID categoryId,
        String categoryName,
        String categorySlug,
        String sku,
        String name,
        String description,
        BigDecimal unitPrice,
        int stockAvailable,
        boolean inStock,
        String imageUrl,
        Instant createdAt
) {

    public static PublicProductResponse from(
            Product product,
            String merchantBrandName,
            String merchantSkuPrefix,
            Category category
    ) {
        String approvedImageUrl = (product.getImageStatus() == ImageStatus.APPROVED)
                ? product.getImageUrl()
                : null;

        return new PublicProductResponse(
                product.getId(),
                product.getStoreId(),
                product.getMerchantId(),
                merchantBrandName,
                merchantSkuPrefix,
                product.getCategoryId(),
                category != null ? category.getName() : null,
                category != null ? category.getSlug() : null,
                product.getSku(),
                product.getName(),
                product.getDescription(),
                product.getUnitPrice(),
                product.getStockAvailable(),
                product.getStockAvailable() > 0,
                approvedImageUrl,
                product.getCreatedAt()
        );
    }
}
