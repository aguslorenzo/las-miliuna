package com.miliuna.api.pos.api.dto;

import com.miliuna.api.order.domain.PaymentMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CreatePosSaleRequest(
        @NotEmpty(message = "Debe incluir al menos un producto en la venta.")
        @Valid
        List<PosLineItemRequest> items,

        @NotNull(message = "El método de pago es obligatorio.")
        PaymentMethod paymentMethod,

        @Size(max = 150, message = "El nombre del cliente no puede superar los 150 caracteres.")
        String customerName,

        @Size(max = 50, message = "El teléfono del cliente no puede superar los 50 caracteres.")
        String customerPhone,

        @Size(max = 1000, message = "Las notas no pueden superar los 1000 caracteres.")
        String notes
) {
}
