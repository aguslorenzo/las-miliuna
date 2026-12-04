package com.miliuna.api.ledger.api.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record MerchantBalanceResponse(
        UUID merchantId,
        String merchantDisplayName,
        String skuPrefix,
        boolean isActive,
        BigDecimal currentBalance,
        BigDecimal currentMonthCredited,
        BigDecimal totalPaidOut,
        Instant lastPayoutAt
) {
}
