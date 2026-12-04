package com.miliuna.api.merchant.api.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record CreateMerchantRequest(
        @NotBlank(message = "El nombre de marca (brandName) es obligatorio")
        @Size(max = 150, message = "El nombre de marca no puede superar los 150 caracteres")
        String brandName,

        @NotBlank(message = "El prefijo de SKU (skuPrefix) es obligatorio")
        String skuPrefix,

        @Size(max = 50, message = "El teléfono de contacto no puede superar los 50 caracteres")
        String contactPhone,

        @Size(max = 255, message = "El email de contacto no puede superar los 255 caracteres")
        String contactEmail,

        String notes,

        @DecimalMin(value = "0.00", message = "El canon mensual debe ser mayor o igual a 0")
        BigDecimal monthlySpaceFee,

        @DecimalMin(value = "0.00", message = "La comisión debe ser mayor o igual a 0")
        @DecimalMax(value = "100.00", message = "La comisión no puede superar 100")
        BigDecimal commissionPercentage,

        @Min(value = 1, message = "El día de vencimiento debe estar entre 1 y 31")
        @Max(value = 31, message = "El día de vencimiento debe estar entre 1 y 31")
        Integer feeDueDay,

        Boolean isActive
) {
}
