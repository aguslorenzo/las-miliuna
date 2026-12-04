package com.miliuna.api.catalog.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateCategoryRequest(
        @NotBlank(message = "El nombre de la categoría es obligatorio")
        @Size(max = 120, message = "El nombre de la categoría no puede superar los 120 caracteres")
        String name,

        @Size(max = 120, message = "El slug de la categoría no puede superar los 120 caracteres")
        String slug,

        Boolean isActive
) {
}
