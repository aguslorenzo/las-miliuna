package com.miliuna.api.ledger.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MerchantFeePaymentRepository extends JpaRepository<MerchantFeePayment, UUID> {

    List<MerchantFeePayment> findByStoreIdAndBillingPeriod(UUID storeId, String billingPeriod);

    Optional<MerchantFeePayment> findByStoreIdAndMerchantIdAndBillingPeriod(
            UUID storeId,
            UUID merchantId,
            String billingPeriod
    );

    boolean existsByStoreIdAndMerchantIdAndBillingPeriod(UUID storeId, UUID merchantId, String billingPeriod);

    @Query("""
            SELECT COALESCE(SUM(f.amount), 0)
            FROM MerchantFeePayment f
            WHERE f.storeId = :storeId
              AND f.paidAt >= :startInstant
              AND f.paidAt < :endExclusiveInstant
            """)
    BigDecimal sumAmountByStoreIdAndPaidAtRange(
            @Param("storeId") UUID storeId,
            @Param("startInstant") Instant startInstant,
            @Param("endExclusiveInstant") Instant endExclusiveInstant
    );
}
