package com.miliuna.api.dashboard.api.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record AdminDashboardRankingsResponse(
        LocalDate from,
        LocalDate to,
        int limit,
        List<MerchantRankingItem> topMerchants,
        List<ProductRankingItem> topProducts
) {

    public record MerchantRankingItem(
            UUID merchantId,
            String merchantDisplayName,
            long unitsSold,
            long orderCount,
            BigDecimal grossRevenue,
            BigDecimal merchantEarnings,
            BigDecimal storeCommissions
    ) {
    }

    public record ProductRankingItem(
            UUID productId,
            String sku,
            String productName,
            UUID merchantId,
            String merchantDisplayName,
            long unitsSold,
            BigDecimal grossRevenue
    ) {
    }
}
