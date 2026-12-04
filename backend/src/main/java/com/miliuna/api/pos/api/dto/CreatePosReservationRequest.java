package com.miliuna.api.pos.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public record CreatePosReservationRequest(
        @NotEmpty(message = "Debe incluir al menos un producto en la reserva.")
        @Valid
        List<PosLineItemRequest> items,

        @Size(max = 100, message = "El usuario de Instagram no puede superar los 100 caracteres.")
        String customerIgHandle,

        @Size(max = 150, message = "El nombre del cliente no puede superar los 150 caracteres.")
        String customerName,

        @Size(max = 50, message = "El teléfono del cliente no puede superar los 50 caracteres.")
        String customerPhone,

        @Size(max = 1000, message = "Las notas no pueden superar los 1000 caracteres.")
        String notes,

        Instant reservationExpiresAt
) {
}
