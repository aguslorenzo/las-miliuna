package com.miliuna.api.catalog.api.dto;

import com.miliuna.api.catalog.domain.ChannelVisibility;
import com.miliuna.api.catalog.domain.ImageStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

public record CreateProductRequest(
        @NotNull(message = "El emprendedor (merchantId) es obligatorio")
        UUID merchantId,

        UUID categoryId,

        @NotBlank(message = "El código (sku) es obligatorio")
        @Size(max = 80, message = "El código (sku) no puede superar los 80 caracteres")
        String sku,

        @NotBlank(message = "El nombre del producto es obligatorio")
        @Size(max = 200, message = "El nombre del producto no puede superar los 200 caracteres")
        String name,

        String description,

        @NotNull(message = "El precio unitario es obligatorio")
        @DecimalMin(value = "0.00", message = "El precio unitario debe ser mayor o igual a 0")
        BigDecimal unitPrice,

        @Min(value = 0, message = "El stock disponible debe ser mayor o igual a 0")
        Integer stockAvailable,

        @Min(value = 0, message = "La cantidad inicial debe ser mayor o igual a 0")
        Integer initialQuantity,

        @Min(value = 0, message = "El umbral de bajo stock debe ser mayor o igual a 0")
        Integer lowStockThreshold,

        ChannelVisibility channelVisibility,

        String imageUrl,

        ImageStatus imageStatus,

        Boolean isActive
) {
}
