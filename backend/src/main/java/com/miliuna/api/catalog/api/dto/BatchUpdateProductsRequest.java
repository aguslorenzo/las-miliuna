package com.miliuna.api.catalog.api.dto;

import com.miliuna.api.catalog.domain.ChannelVisibility;
import com.miliuna.api.catalog.domain.ImageStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record BatchUpdateProductsRequest(
        @NotEmpty(message = "La lista de productos a actualizar no puede estar vacía")
        @Valid
        List<BatchProductItem> items
) {

    public record BatchProductItem(
            @NotNull(message = "El id del producto es obligatorio")
            UUID id,

            @NotNull(message = "La versión (version) del producto es obligatoria para control de concurrencia")
            Long version,

            UUID categoryId,

            @Size(max = 200, message = "El nombre del producto no puede superar los 200 caracteres")
            String name,

            @DecimalMin(value = "0.00", message = "El precio unitario debe ser mayor o igual a 0")
            BigDecimal unitPrice,

            @Min(value = 0, message = "El stock disponible debe ser mayor o igual a 0")
            Integer stockAvailable,

            @Min(value = 0, message = "El umbral de bajo stock debe ser mayor o igual a 0")
            Integer lowStockThreshold,

            ChannelVisibility channelVisibility,

            String imageUrl,

            ImageStatus imageStatus,

            Boolean isActive
    ) {
    }
}
