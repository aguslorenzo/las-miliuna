package com.miliuna.api.dashboard.api.dto;

import com.miliuna.api.order.domain.OrderChannel;
import com.miliuna.api.order.domain.PaymentMethod;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record AdminDashboardSummaryResponse(
        LocalDate from,
        LocalDate to,
        BigDecimal grossRevenue,
        long orderCount,
        BigDecimal averageTicket,
        BigDecimal storeCommissionsIncome,
        BigDecimal monthlyFeesIncome,
        BigDecimal storeOwnTotalIncome,
        List<ChannelBreakdownItem> salesByChannel,
        List<PaymentMethodBreakdownItem> salesByPaymentMethod,
        List<DailySalesPoint> dailySeries,
        OperationalAlerts alerts
) {

    public record ChannelBreakdownItem(
            OrderChannel channel,
            long orderCount,
            BigDecimal totalAmount
    ) {
    }

    public record PaymentMethodBreakdownItem(
            PaymentMethod paymentMethod,
            long orderCount,
            BigDecimal totalAmount
    ) {
    }

    public record DailySalesPoint(
            LocalDate date,
            long orderCount,
            BigDecimal grossRevenue
    ) {
    }

    public record OperationalAlerts(
            long ordersPendingDispatch,
            long ordersWithStockConflict,
            long overdueIgLiveReservations,
            long redStockProducts,
            long yellowStockProducts,
            BigDecimal totalMerchantDebt,
            long currentMonthPendingFees,
            long currentMonthOverdueFees
    ) {
    }
}
