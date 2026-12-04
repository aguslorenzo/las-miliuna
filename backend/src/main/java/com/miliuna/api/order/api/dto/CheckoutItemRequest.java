package com.miliuna.api.order.api.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record CheckoutItemRequest(
        @NotNull(message = "El identificador del producto es obligatorio.")
        UUID productId,

        @NotNull(message = "La cantidad del producto es obligatoria.")
        @Min(value = 1, message = "La cantidad debe ser al menos 1.")
        Integer quantity
) {
}
