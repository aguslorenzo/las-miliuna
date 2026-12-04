package com.miliuna.api.order.api.dto;

import com.miliuna.api.order.domain.FulfillmentType;
import com.miliuna.api.order.domain.PaymentMethod;
import jakarta.validation.constraints.NotNull;

public record ConfirmOrderPaymentRequest(
        @NotNull(message = "El método de pago es obligatorio.")
        PaymentMethod paymentMethod,

        @NotNull(message = "El tipo de entrega (fulfillmentType) es obligatorio.")
        FulfillmentType fulfillmentType,

        boolean immediatePickup
) {
}
