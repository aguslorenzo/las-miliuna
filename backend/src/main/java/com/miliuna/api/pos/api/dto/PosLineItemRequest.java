package com.miliuna.api.pos.api.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record PosLineItemRequest(
        @NotNull(message = "El identificador del producto es obligatorio.")
        UUID productId,

        @Min(value = 1, message = "La cantidad debe ser al menos 1.")
        int quantity
) {
}
