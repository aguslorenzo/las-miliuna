package com.miliuna.api.ledger.api.dto;

import com.miliuna.api.ledger.domain.FeePaymentMethod;
import com.miliuna.api.ledger.domain.MerchantFeePayment;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.UUID;

public record MerchantFeePaymentResponse(
        UUID id,
        UUID storeId,
        UUID merchantId,
        String billingPeriod,
        BigDecimal amount,
        FeePaymentMethod paymentMethod,
        Instant paidAt,
        String notes,
        UUID createdByUserId,
        Instant createdAt
) {

    public static MerchantFeePaymentResponse from(MerchantFeePayment payment) {
        return new MerchantFeePaymentResponse(
                payment.getId(),
                payment.getStoreId(),
                payment.getMerchantId(),
                payment.getBillingPeriod(),
                payment.getAmount().setScale(2, RoundingMode.HALF_UP),
                payment.getPaymentMethod(),
                payment.getPaidAt(),
                payment.getNotes(),
                payment.getCreatedByUserId(),
                payment.getCreatedAt()
        );
    }
}
