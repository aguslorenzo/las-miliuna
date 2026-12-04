package com.miliuna.api.order.api.dto;

import com.miliuna.api.order.domain.OrderStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateOrderStatusRequest(
        @NotNull(message = "El estado destino es obligatorio.")
        OrderStatus status,

        @Size(max = 1000, message = "Las notas no pueden superar los 1000 caracteres.")
        String notes
) {
}
