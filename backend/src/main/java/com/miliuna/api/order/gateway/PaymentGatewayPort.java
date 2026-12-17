package com.miliuna.api.order.gateway;

import java.util.Optional;
import java.util.UUID;

public interface PaymentGatewayPort {

    PreferenceResult createPreference(CreatePreferenceCommand command);

    PaymentInfoResult getPaymentInfo(String paymentId);

    default Optional<PaymentInfoResult> findLatestPaymentByExternalReference(UUID orderId) {
        return Optional.empty();
    }
}
