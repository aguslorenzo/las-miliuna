package com.miliuna.api.ledger.api.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record MerchantLedgerStatementResponse(
        UUID merchantId,
        String merchantDisplayName,
        BigDecimal currentBalance,
        List<MerchantLedgerEntryResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {
}
