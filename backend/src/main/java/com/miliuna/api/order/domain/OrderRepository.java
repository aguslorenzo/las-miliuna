package com.miliuna.api.order.domain;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrderRepository extends JpaRepository<Order, UUID>, JpaSpecificationExecutor<Order> {

    Optional<Order> findByStoreIdAndOrderNumber(UUID storeId, String orderNumber);

    Optional<Order> findByIdAndStoreId(UUID id, UUID storeId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM Order o WHERE o.id = :id")
    Optional<Order> findByIdForUpdate(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM Order o WHERE o.id = :id AND o.storeId = :storeId")
    Optional<Order> findByIdAndStoreIdForUpdate(@Param("id") UUID id, @Param("storeId") UUID storeId);

    @Query("SELECT o.id FROM Order o WHERE o.status = com.miliuna.api.order.domain.OrderStatus.PENDING_PAYMENT AND o.reservationExpiresAt IS NOT NULL AND o.reservationExpiresAt < :cutoff ORDER BY o.reservationExpiresAt ASC")
    List<UUID> findExpiredPendingOrderIds(@Param("cutoff") Instant cutoff);

    @Query(
            value = "SELECT * FROM orders WHERE id = :id AND status = 'PENDING_PAYMENT' FOR UPDATE SKIP LOCKED",
            nativeQuery = true
    )
    Optional<Order> lockPendingOrderSkipLocked(@Param("id") UUID id);

    long countByStoreIdAndStatus(UUID storeId, OrderStatus status);

    @Query("""
            SELECT COUNT(o)
            FROM Order o
            WHERE o.storeId = :storeId
              AND o.status = com.miliuna.api.order.domain.OrderStatus.RESERVED_IG_LIVE
              AND o.reservationExpiresAt IS NOT NULL
              AND o.reservationExpiresAt < :now
            """)
    long countOverdueIgLiveReservations(@Param("storeId") UUID storeId, @Param("now") Instant now);

    @Query("""
            SELECT
                COUNT(o) AS orderCount,
                COALESCE(SUM(o.totalAmount), 0) AS grossRevenue
            FROM Order o
            WHERE o.storeId = :storeId
              AND o.status IN :statuses
              AND o.paidAt IS NOT NULL
              AND o.paidAt >= :startInstant
              AND o.paidAt < :endExclusiveInstant
            """)
    PaidSummaryProjection aggregatePaidSummary(
            @Param("storeId") UUID storeId,
            @Param("statuses") Collection<OrderStatus> statuses,
            @Param("startInstant") Instant startInstant,
            @Param("endExclusiveInstant") Instant endExclusiveInstant
    );

    @Query("""
            SELECT
                o.channel AS channel,
                COUNT(o) AS orderCount,
                COALESCE(SUM(o.totalAmount), 0) AS totalAmount
            FROM Order o
            WHERE o.storeId = :storeId
              AND o.status IN :statuses
              AND o.paidAt IS NOT NULL
              AND o.paidAt >= :startInstant
              AND o.paidAt < :endExclusiveInstant
            GROUP BY o.channel
            ORDER BY COALESCE(SUM(o.totalAmount), 0) DESC
            """)
    List<ChannelBreakdownProjection> aggregatePaidByChannel(
            @Param("storeId") UUID storeId,
            @Param("statuses") Collection<OrderStatus> statuses,
            @Param("startInstant") Instant startInstant,
            @Param("endExclusiveInstant") Instant endExclusiveInstant
    );

    @Query("""
            SELECT
                o.paymentMethod AS paymentMethod,
                COUNT(o) AS orderCount,
                COALESCE(SUM(o.totalAmount), 0) AS totalAmount
            FROM Order o
            WHERE o.storeId = :storeId
              AND o.status IN :statuses
              AND o.paidAt IS NOT NULL
              AND o.paidAt >= :startInstant
              AND o.paidAt < :endExclusiveInstant
            GROUP BY o.paymentMethod
            ORDER BY COALESCE(SUM(o.totalAmount), 0) DESC
            """)
    List<PaymentMethodBreakdownProjection> aggregatePaidByPaymentMethod(
            @Param("storeId") UUID storeId,
            @Param("statuses") Collection<OrderStatus> statuses,
            @Param("startInstant") Instant startInstant,
            @Param("endExclusiveInstant") Instant endExclusiveInstant
    );

    @Query(
            value = """
                    SELECT
                        CAST(o.paid_at AT TIME ZONE 'America/Argentina/Buenos_Aires' AS DATE) AS saleDate,
                        COUNT(o.id) AS orderCount,
                        COALESCE(SUM(o.total_amount), 0) AS grossRevenue
                    FROM orders o
                    WHERE o.store_id = :storeId
                      AND o.status IN (:statuses)
                      AND o.paid_at IS NOT NULL
                      AND o.paid_at >= :startInstant
                      AND o.paid_at < :endExclusiveInstant
                    GROUP BY CAST(o.paid_at AT TIME ZONE 'America/Argentina/Buenos_Aires' AS DATE)
                    ORDER BY saleDate ASC
                    """,
            nativeQuery = true
    )
    List<DailySalesProjection> aggregateDailySeriesAr(
            @Param("storeId") UUID storeId,
            @Param("statuses") Collection<String> statuses,
            @Param("startInstant") Instant startInstant,
            @Param("endExclusiveInstant") Instant endExclusiveInstant
    );

    interface PaidSummaryProjection {
        long getOrderCount();
        BigDecimal getGrossRevenue();
    }

    interface ChannelBreakdownProjection {
        OrderChannel getChannel();
        long getOrderCount();
        BigDecimal getTotalAmount();
    }

    interface PaymentMethodBreakdownProjection {
        PaymentMethod getPaymentMethod();
        long getOrderCount();
        BigDecimal getTotalAmount();
    }

    interface DailySalesProjection {
        LocalDate getSaleDate();
        long getOrderCount();
        BigDecimal getGrossRevenue();
    }
}
