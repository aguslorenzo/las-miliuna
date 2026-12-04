package com.miliuna.api.ledger.api.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record RegisterPayoutRequest(
        @NotNull(message = "El monto a liquidar es obligatorio.")
        @DecimalMin(value = "0.01", message = "El monto a liquidar debe ser mayor a cero.")
        BigDecimal amount,

        @Size(max = 500, message = "Las notas no pueden superar los 500 caracteres.")
        String notes,

        @Size(max = 100, message = "La clave de idempotencia no puede superar los 100 caracteres.")
        String idempotencyKey
) {
}
