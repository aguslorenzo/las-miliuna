package com.miliuna.api.ledger.api.dto;

import com.miliuna.api.ledger.domain.FeePaymentMethod;
import com.miliuna.api.ledger.domain.FeeStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record MerchantFeeStatusResponse(
        UUID merchantId,
        String merchantDisplayName,
        String skuPrefix,
        String contactPhone,
        boolean isActive,
        String billingPeriod,
        BigDecimal expectedAmount,
        LocalDate dueDate,
        FeeStatus status,
        UUID paymentId,
        BigDecimal paidAmount,
        FeePaymentMethod paymentMethod,
        Instant paidAt,
        String notes,
        UUID createdByUserId
) {
}
