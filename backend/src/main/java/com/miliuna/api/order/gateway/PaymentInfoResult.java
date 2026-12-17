package com.miliuna.api.order.gateway;

import java.math.BigDecimal;

public record PaymentInfoResult(
        String paymentId,
        String status,
        String externalReference,
        BigDecimal transactionAmount,
        String currencyId,
        String statusDetail,
        String paymentMethodId,
        String paymentTypeId
) {
    public PaymentInfoResult(
            String paymentId,
            String status,
            String externalReference,
            BigDecimal transactionAmount,
            String currencyId
    ) {
        this(paymentId, status, externalReference, transactionAmount, currencyId, null, null, null);
    }
}
