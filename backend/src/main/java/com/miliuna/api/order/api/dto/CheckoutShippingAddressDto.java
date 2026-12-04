package com.miliuna.api.order.api.dto;

import jakarta.validation.constraints.Size;

public record CheckoutShippingAddressDto(
        @Size(max = 200, message = "La calle y número no pueden superar los 200 caracteres.")
        String street,

        @Size(max = 120, message = "La ciudad o localidad no puede superar los 120 caracteres.")
        String city,

        @Size(max = 120, message = "La provincia no puede superar los 120 caracteres.")
        String province,

        @Size(max = 20, message = "El código postal no puede superar los 20 caracteres.")
        String zipCode,

        @Size(max = 300, message = "Las referencias adicionales no pueden superar los 300 caracteres.")
        String notes
) {
}
