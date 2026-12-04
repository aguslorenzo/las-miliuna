package com.miliuna.api.order.api.dto;

import com.miliuna.api.order.domain.FulfillmentType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CheckoutRequest(
        @NotEmpty(message = "El carrito de compras no puede estar vacío.")
        @Valid
        List<CheckoutItemRequest> items,

        @NotNull(message = "El tipo de entrega (fulfillmentType) es obligatorio.")
        FulfillmentType fulfillmentType,

        @NotBlank(message = "El nombre del comprador es obligatorio.")
        @Size(max = 150, message = "El nombre del comprador no puede superar los 150 caracteres.")
        String customerName,

        @NotBlank(message = "El teléfono de contacto es obligatorio.")
        @Size(max = 50, message = "El teléfono no puede superar los 50 caracteres.")
        String customerPhone,

        @Email(message = "El correo electrónico del comprador no tiene un formato válido.")
        @Size(max = 255, message = "El correo electrónico no puede superar los 255 caracteres.")
        String customerEmail,

        @Valid
        CheckoutShippingAddressDto shippingAddress,

        @Size(max = 500, message = "Las notas del pedido no pueden superar los 500 caracteres.")
        String notes
) {
}
