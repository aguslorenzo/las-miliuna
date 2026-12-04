package com.miliuna.api.order.gateway;

public interface PaymentGatewayPort {

    PreferenceResult createPreference(CreatePreferenceCommand command);

    PaymentInfoResult getPaymentInfo(String paymentId);
}
