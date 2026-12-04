package com.miliuna.api.ledger.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record RegisterManualAdjustmentRequest(
        @NotNull(message = "El monto del ajuste es obligatorio.")
        BigDecimal amount,

        @NotBlank(message = "El motivo del ajuste manual es obligatorio.")
        @Size(max = 500, message = "El motivo del ajuste no puede superar los 500 caracteres.")
        String reason,

        @Size(max = 100, message = "La clave de idempotencia no puede superar los 100 caracteres.")
        String idempotencyKey
) {
}
