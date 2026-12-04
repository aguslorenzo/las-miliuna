package com.miliuna.api.ledger.api.dto;

import com.miliuna.api.ledger.domain.LedgerEntryType;
import com.miliuna.api.ledger.domain.MerchantLedgerEntry;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.UUID;

public record MerchantLedgerEntryResponse(
        UUID id,
        UUID storeId,
        UUID merchantId,
        UUID orderId,
        LedgerEntryType entryType,
        BigDecimal amount,
        String description,
        String idempotencyKey,
        UUID createdByUserId,
        Instant createdAt
) {

    public static MerchantLedgerEntryResponse from(MerchantLedgerEntry entry) {
        return new MerchantLedgerEntryResponse(
                entry.getId(),
                entry.getStoreId(),
                entry.getMerchantId(),
                entry.getOrderId(),
                entry.getEntryType(),
                entry.getAmount().setScale(2, RoundingMode.HALF_UP),
                entry.getDescription(),
                entry.getIdempotencyKey(),
                entry.getCreatedByUserId(),
                entry.getCreatedAt()
        );
    }
}
