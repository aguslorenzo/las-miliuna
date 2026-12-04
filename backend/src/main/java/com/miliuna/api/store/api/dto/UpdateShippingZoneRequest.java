package com.miliuna.api.store.api.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record UpdateShippingZoneRequest(
        @Size(max = 120, message = "El nombre de la zona no puede superar los 120 caracteres.")
        String name,

        String zipCodePatterns,

        @DecimalMin(value = "0.00", message = "El costo estimado de envío debe ser mayor o igual a 0.")
        BigDecimal price,

        Integer priority,

        Boolean isActive
) {
}
