package com.miliuna.api.ledger.api.dto;

import com.miliuna.api.ledger.domain.FeePaymentMethod;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record PayMerchantFeeRequest(
        @NotBlank(message = "El período de facturación es obligatorio (formato YYYY-MM).")
        @Pattern(regexp = "^\\d{4}-(0[1-9]|1[0-2])$", message = "El período de facturación debe tener formato YYYY-MM.")
        String billingPeriod,

        @NotNull(message = "El monto de la cuota es obligatorio.")
        @DecimalMin(value = "0.01", message = "El monto de la cuota debe ser mayor a cero.")
        BigDecimal amount,

        @NotNull(message = "El método de pago es obligatorio (CASH o TRANSFER_QR).")
        FeePaymentMethod paymentMethod,

        @Size(max = 500, message = "Las notas no pueden superar los 500 caracteres.")
        String notes
) {
}
