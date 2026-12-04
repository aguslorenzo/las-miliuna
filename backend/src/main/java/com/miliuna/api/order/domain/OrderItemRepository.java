package com.miliuna.api.order.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface OrderItemRepository extends JpaRepository<OrderItem, UUID> {

    List<OrderItem> findByOrderId(UUID orderId);

    List<OrderItem> findByOrderIdOrderByCreatedAtAsc(UUID orderId);

    @Query("""
            SELECT COALESCE(SUM(oi.storeCommissionAmount), 0)
            FROM OrderItem oi
            JOIN Order o ON o.id = oi.orderId
            WHERE o.storeId = :storeId
              AND o.status IN :statuses
              AND o.paidAt IS NOT NULL
              AND o.paidAt >= :startInstant
              AND o.paidAt < :endExclusiveInstant
            """)
    BigDecimal sumStoreCommissionsForPaidOrders(
            @Param("storeId") UUID storeId,
            @Param("statuses") Collection<OrderStatus> statuses,
            @Param("startInstant") Instant startInstant,
            @Param("endExclusiveInstant") Instant endExclusiveInstant
    );

    @Query(
            value = """
                    SELECT
                        oi.merchant_id AS merchantId,
                        m.display_name AS merchantDisplayName,
                        COALESCE(SUM(oi.quantity), 0) AS unitsSold,
                        COUNT(DISTINCT oi.order_id) AS orderCount,
                        COALESCE(SUM(oi.subtotal_amount), 0) AS grossRevenue,
                        COALESCE(SUM(oi.merchant_earning_amount), 0) AS merchantEarnings,
                        COALESCE(SUM(oi.store_commission_amount), 0) AS storeCommissions
                    FROM order_items oi
                    JOIN orders o ON o.id = oi.order_id
                    JOIN merchants m ON m.id = oi.merchant_id
                    WHERE o.store_id = :storeId
                      AND o.status IN (:statuses)
                      AND o.paid_at IS NOT NULL
                      AND o.paid_at >= :startInstant
                      AND o.paid_at < :endExclusiveInstant
                    GROUP BY oi.merchant_id, m.display_name
                    ORDER BY grossRevenue DESC, unitsSold DESC, m.display_name ASC
                    LIMIT :limit
                    """,
            nativeQuery = true
    )
    List<MerchantRankingProjection> findTopMerchantsByRevenue(
            @Param("storeId") UUID storeId,
            @Param("statuses") Collection<String> statuses,
            @Param("startInstant") Instant startInstant,
            @Param("endExclusiveInstant") Instant endExclusiveInstant,
            @Param("limit") int limit
    );

    @Query(
            value = """
                    SELECT
                        oi.product_id AS productId,
                        COALESCE(p.sku, MAX(oi.sku_snapshot)) AS sku,
                        COALESCE(p.name, MAX(oi.product_name_snapshot)) AS productName,
                        oi.merchant_id AS merchantId,
                        m.display_name AS merchantDisplayName,
                        COALESCE(SUM(oi.quantity), 0) AS unitsSold,
                        COALESCE(SUM(oi.subtotal_amount), 0) AS grossRevenue
                    FROM order_items oi
                    JOIN orders o ON o.id = oi.order_id
                    JOIN merchants m ON m.id = oi.merchant_id
                    LEFT JOIN products p ON p.id = oi.product_id
                    WHERE o.store_id = :storeId
                      AND o.status IN (:statuses)
                      AND o.paid_at IS NOT NULL
                      AND o.paid_at >= :startInstant
                      AND o.paid_at < :endExclusiveInstant
                    GROUP BY oi.product_id, p.sku, p.name, oi.merchant_id, m.display_name
                    ORDER BY unitsSold DESC, grossRevenue DESC, productName ASC
                    LIMIT :limit
                    """,
            nativeQuery = true
    )
    List<ProductRankingProjection> findTopProductsBySales(
            @Param("storeId") UUID storeId,
            @Param("statuses") Collection<String> statuses,
            @Param("startInstant") Instant startInstant,
            @Param("endExclusiveInstant") Instant endExclusiveInstant,
            @Param("limit") int limit
    );

    interface MerchantRankingProjection {
        UUID getMerchantId();
        String getMerchantDisplayName();
        long getUnitsSold();
        long getOrderCount();
        BigDecimal getGrossRevenue();
        BigDecimal getMerchantEarnings();
        BigDecimal getStoreCommissions();
    }

    interface ProductRankingProjection {
        UUID getProductId();
        String getSku();
        String getProductName();
        UUID getMerchantId();
        String getMerchantDisplayName();
        long getUnitsSold();
        BigDecimal getGrossRevenue();
    }
}
