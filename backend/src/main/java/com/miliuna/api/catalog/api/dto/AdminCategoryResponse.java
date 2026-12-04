package com.miliuna.api.catalog.api.dto;

import com.miliuna.api.catalog.domain.Category;

import java.time.Instant;
import java.util.UUID;

public record AdminCategoryResponse(
        UUID id,
        UUID storeId,
        String name,
        String slug,
        boolean isActive,
        Instant createdAt,
        Instant updatedAt
) {

    public static AdminCategoryResponse from(Category category) {
        return new AdminCategoryResponse(
                category.getId(),
                category.getStoreId(),
                category.getName(),
                category.getSlug(),
                category.isActive(),
                category.getCreatedAt(),
                category.getUpdatedAt()
        );
    }
}
