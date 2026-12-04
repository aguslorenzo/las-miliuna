package com.miliuna.api.order.api.dto;

import jakarta.validation.constraints.Size;

public record CancelOrderRequest(
        @Size(max = 500, message = "El motivo de cancelación no puede superar los 500 caracteres.")
        String reason
) {
}
