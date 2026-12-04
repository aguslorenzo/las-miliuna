package com.miliuna.api.store.api.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record CreateShippingZoneRequest(
        @NotBlank(message = "El nombre de la zona de envío es obligatorio.")
        @Size(max = 120, message = "El nombre de la zona no puede superar los 120 caracteres.")
        String name,

        @NotBlank(message = "Los patrones de código postal son obligatorios.")
        String zipCodePatterns,

        @NotNull(message = "El costo estimado de envío es obligatorio.")
        @DecimalMin(value = "0.00", message = "El costo estimado de envío debe ser mayor o igual a 0.")
        BigDecimal price,

        Integer priority,

        Boolean isActive
) {
}
