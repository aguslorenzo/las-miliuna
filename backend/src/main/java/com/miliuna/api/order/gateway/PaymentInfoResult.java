package com.miliuna.api.order.gateway;

import java.math.BigDecimal;

public record PaymentInfoResult(
        String paymentId,
        String status,
        String externalReference,
        BigDecimal transactionAmount,
        String currencyId
) {
}
