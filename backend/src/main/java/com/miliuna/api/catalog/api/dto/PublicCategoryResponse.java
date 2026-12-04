package com.miliuna.api.catalog.api.dto;

import com.miliuna.api.catalog.domain.Category;

import java.util.UUID;

public record PublicCategoryResponse(
        UUID id,
        String name,
        String slug
) {

    public static PublicCategoryResponse from(Category category) {
        return new PublicCategoryResponse(
                category.getId(),
                category.getName(),
                category.getSlug()
        );
    }
}
