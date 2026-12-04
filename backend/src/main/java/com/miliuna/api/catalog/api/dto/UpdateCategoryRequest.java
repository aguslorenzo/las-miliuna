package com.miliuna.api.catalog.api.dto;

import jakarta.validation.constraints.Size;

public record UpdateCategoryRequest(
        @Size(max = 120, message = "El nombre de la categoría no puede superar los 120 caracteres")
        String name,

        @Size(max = 120, message = "El slug de la categoría no puede superar los 120 caracteres")
        String slug,

        Boolean isActive
) {
}
