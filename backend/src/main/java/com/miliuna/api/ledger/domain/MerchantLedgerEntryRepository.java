package com.miliuna.api.ledger.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MerchantLedgerEntryRepository
        extends JpaRepository<MerchantLedgerEntry, UUID>, JpaSpecificationExecutor<MerchantLedgerEntry> {

    List<MerchantLedgerEntry> findByStoreIdAndMerchantIdOrderByCreatedAtDesc(UUID storeId, UUID merchantId);

    List<MerchantLedgerEntry> findByOrderId(UUID orderId);

    boolean existsByOrderIdAndMerchantIdAndEntryType(UUID orderId, UUID merchantId, LedgerEntryType entryType);

    Optional<MerchantLedgerEntry> findByStoreIdAndMerchantIdAndIdempotencyKey(
            UUID storeId,
            UUID merchantId,
            String idempotencyKey
    );

    @Query("""
            SELECT COALESCE(SUM(e.amount), 0)
            FROM MerchantLedgerEntry e
            WHERE e.storeId = :storeId
              AND e.merchantId = :merchantId
            """)
    BigDecimal sumBalanceByStoreIdAndMerchantId(
            @Param("storeId") UUID storeId,
            @Param("merchantId") UUID merchantId
    );

    @Query(
            value = """
                    SELECT
                        sm.merchant_id AS merchantId,
                        m.display_name AS merchantDisplayName,
                        sm.sku_prefix AS skuPrefix,
                        sm.is_active AS active,
                        COALESCE(SUM(mle.amount), 0) AS currentBalance,
                        COALESCE(SUM(
                            CASE
                                WHEN mle.entry_type = 'SALE_CREDIT'
                                 AND mle.created_at >= :monthStart
                                 AND mle.created_at < :nextMonthStart
                                THEN mle.amount
                                ELSE 0
                            END
                        ), 0) AS currentMonthCredited,
                        COALESCE(SUM(
                            CASE
                                WHEN mle.entry_type = 'PAYOUT_DEBIT'
                                THEN ABS(mle.amount)
                                ELSE 0
                            END
                        ), 0) AS totalPaidOut,
                        MAX(
                            CASE
                                WHEN mle.entry_type = 'PAYOUT_DEBIT'
                                THEN mle.created_at
                                ELSE NULL
                            END
                        ) AS lastPayoutAt
                    FROM store_merchants sm
                    JOIN merchants m ON m.id = sm.merchant_id
                    LEFT JOIN merchant_ledger_entries mle
                           ON mle.store_id = sm.store_id
                          AND mle.merchant_id = sm.merchant_id
                    WHERE sm.store_id = :storeId
                    GROUP BY sm.merchant_id, m.display_name, sm.sku_prefix, sm.is_active
                    HAVING sm.is_active = TRUE OR COALESCE(SUM(mle.amount), 0) <> 0
                    ORDER BY COALESCE(SUM(mle.amount), 0) DESC, m.display_name ASC
                    """,
            nativeQuery = true
    )
    List<MerchantBalanceProjection> findStoreMerchantBalances(
            @Param("storeId") UUID storeId,
            @Param("monthStart") Instant monthStart,
            @Param("nextMonthStart") Instant nextMonthStart
    );

    @Query(
            value = """
                    SELECT COALESCE(SUM(sub.balance), 0)
                    FROM (
                        SELECT SUM(mle.amount) AS balance
                        FROM merchant_ledger_entries mle
                        WHERE mle.store_id = :storeId
                        GROUP BY mle.merchant_id
                        HAVING SUM(mle.amount) > 0
                    ) sub
                    """,
            nativeQuery = true
    )
    BigDecimal sumPositiveMerchantDebtByStoreId(@Param("storeId") UUID storeId);

    interface MerchantBalanceProjection {
        UUID getMerchantId();
        String getMerchantDisplayName();
        String getSkuPrefix();
        boolean isActive();
        BigDecimal getCurrentBalance();
        BigDecimal getCurrentMonthCredited();
        BigDecimal getTotalPaidOut();
        Instant getLastPayoutAt();
    }
}
