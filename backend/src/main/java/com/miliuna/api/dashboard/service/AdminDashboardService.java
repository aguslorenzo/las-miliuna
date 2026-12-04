package com.miliuna.api.dashboard.service;

import com.miliuna.api.catalog.domain.ProductRepository;
import com.miliuna.api.common.time.ArgentinaTime;
import com.miliuna.api.dashboard.api.dto.AdminDashboardRankingsResponse;
import com.miliuna.api.dashboard.api.dto.AdminDashboardSummaryResponse;
import com.miliuna.api.ledger.api.dto.MerchantFeeStatusResponse;
import com.miliuna.api.ledger.domain.FeeStatus;
import com.miliuna.api.ledger.domain.MerchantFeePaymentRepository;
import com.miliuna.api.ledger.domain.MerchantLedgerEntryRepository;
import com.miliuna.api.ledger.service.MerchantFeeService;
import com.miliuna.api.order.domain.OrderItemRepository;
import com.miliuna.api.order.domain.OrderRepository;
import com.miliuna.api.order.domain.OrderStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class AdminDashboardService {

    private static final int MAX_RANGE_DAYS = 366;
    private static final int MAX_RANKINGS_LIMIT = 100;

    static final Set<OrderStatus> PAID_REVENUE_STATUSES = EnumSet.of(
            OrderStatus.PAID,
            OrderStatus.PAID_PENDING_DISPATCH,
            OrderStatus.READY_FOR_PICKUP,
            OrderStatus.SHIPPED,
            OrderStatus.COMPLETED
    );

    private static final List<String> PAID_REVENUE_STATUS_NAMES = PAID_REVENUE_STATUSES.stream()
            .map(Enum::name)
            .toList();

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final ProductRepository productRepository;
    private final MerchantLedgerEntryRepository ledgerRepository;
    private final MerchantFeePaymentRepository feePaymentRepository;
    private final MerchantFeeService merchantFeeService;

    public AdminDashboardService(
            OrderRepository orderRepository,
            OrderItemRepository orderItemRepository,
            ProductRepository productRepository,
            MerchantLedgerEntryRepository ledgerRepository,
            MerchantFeePaymentRepository feePaymentRepository,
            MerchantFeeService merchantFeeService
    ) {
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.productRepository = productRepository;
        this.ledgerRepository = ledgerRepository;
        this.feePaymentRepository = feePaymentRepository;
        this.merchantFeeService = merchantFeeService;
    }

    @Transactional(readOnly = true)
    public AdminDashboardSummaryResponse getSummary(UUID storeId, LocalDate fromParam, LocalDate toParam) {
        DateRange range = resolveAndValidateRange(fromParam, toParam);
        Instant startInstant = ArgentinaTime.startOfDayAr(range.from());
        Instant endExclusiveInstant = ArgentinaTime.startOfNextDayAr(range.to());

        OrderRepository.PaidSummaryProjection paidSummary = orderRepository.aggregatePaidSummary(
                storeId,
                PAID_REVENUE_STATUSES,
                startInstant,
                endExclusiveInstant
        );

        long orderCount = paidSummary != null ? paidSummary.getOrderCount() : 0L;
        BigDecimal grossRevenue = scaleMoney(paidSummary != null ? paidSummary.getGrossRevenue() : BigDecimal.ZERO);
        BigDecimal averageTicket = orderCount == 0
                ? scaleMoney(BigDecimal.ZERO)
                : grossRevenue.divide(BigDecimal.valueOf(orderCount), 2, RoundingMode.HALF_UP);

        BigDecimal storeCommissionsIncome = scaleMoney(
                orderItemRepository.sumStoreCommissionsForPaidOrders(
                        storeId,
                        PAID_REVENUE_STATUSES,
                        startInstant,
                        endExclusiveInstant
                )
        );
        BigDecimal monthlyFeesIncome = scaleMoney(
                feePaymentRepository.sumAmountByStoreIdAndPaidAtRange(storeId, startInstant, endExclusiveInstant)
        );
        BigDecimal storeOwnTotalIncome = storeCommissionsIncome.add(monthlyFeesIncome).setScale(2, RoundingMode.HALF_UP);

        List<AdminDashboardSummaryResponse.ChannelBreakdownItem> salesByChannel = orderRepository
                .aggregatePaidByChannel(storeId, PAID_REVENUE_STATUSES, startInstant, endExclusiveInstant)
                .stream()
                .map(row -> new AdminDashboardSummaryResponse.ChannelBreakdownItem(
                        row.getChannel(),
                        row.getOrderCount(),
                        scaleMoney(row.getTotalAmount())
                ))
                .toList();

        List<AdminDashboardSummaryResponse.PaymentMethodBreakdownItem> salesByPaymentMethod = orderRepository
                .aggregatePaidByPaymentMethod(storeId, PAID_REVENUE_STATUSES, startInstant, endExclusiveInstant)
                .stream()
                .map(row -> new AdminDashboardSummaryResponse.PaymentMethodBreakdownItem(
                        row.getPaymentMethod(),
                        row.getOrderCount(),
                        scaleMoney(row.getTotalAmount())
                ))
                .toList();

        List<AdminDashboardSummaryResponse.DailySalesPoint> dailySeries = buildContinuousDailySeries(
                storeId,
                range.from(),
                range.to(),
                startInstant,
                endExclusiveInstant
        );

        // Real-time operational alerts
        long ordersPendingDispatch = orderRepository.countByStoreIdAndStatus(storeId, OrderStatus.PAID_PENDING_DISPATCH);
        long ordersWithStockConflict = orderRepository.countByStoreIdAndStatus(storeId, OrderStatus.PAID_STOCK_CONFLICT);
        long overdueIgLiveReservations = orderRepository.countOverdueIgLiveReservations(storeId, Instant.now());
        long redStockProducts = productRepository.countActiveRedStockByStoreId(storeId);
        long yellowStockProducts = productRepository.countActiveYellowStockByStoreId(storeId);
        BigDecimal totalMerchantDebt = scaleMoney(ledgerRepository.sumPositiveMerchantDebtByStoreId(storeId));

        List<MerchantFeeStatusResponse> currentMonthFees = merchantFeeService.listFeesForYearMonth(
                storeId,
                ArgentinaTime.currentYearMonthAr()
        );
        long currentMonthPendingFees = currentMonthFees.stream()
                .filter(f -> f.status() == FeeStatus.PENDING)
                .count();
        long currentMonthOverdueFees = currentMonthFees.stream()
                .filter(f -> f.status() == FeeStatus.OVERDUE)
                .count();

        AdminDashboardSummaryResponse.OperationalAlerts alerts = new AdminDashboardSummaryResponse.OperationalAlerts(
                ordersPendingDispatch,
                ordersWithStockConflict,
                overdueIgLiveReservations,
                redStockProducts,
                yellowStockProducts,
                totalMerchantDebt,
                currentMonthPendingFees,
                currentMonthOverdueFees
        );

        return new AdminDashboardSummaryResponse(
                range.from(),
                range.to(),
                grossRevenue,
                orderCount,
                averageTicket,
                storeCommissionsIncome,
                monthlyFeesIncome,
                storeOwnTotalIncome,
                salesByChannel,
                salesByPaymentMethod,
                dailySeries,
                alerts
        );
    }

    @Transactional(readOnly = true)
    public AdminDashboardRankingsResponse getRankings(
            UUID storeId,
            LocalDate fromParam,
            LocalDate toParam,
            int limit
    ) {
        if (limit < 1 || limit > MAX_RANKINGS_LIMIT) {
            throw new IllegalArgumentException(
                    "El parámetro 'limit' debe estar entre 1 y " + MAX_RANKINGS_LIMIT + "."
            );
        }

        DateRange range = resolveAndValidateRange(fromParam, toParam);
        Instant startInstant = ArgentinaTime.startOfDayAr(range.from());
        Instant endExclusiveInstant = ArgentinaTime.startOfNextDayAr(range.to());

        List<AdminDashboardRankingsResponse.MerchantRankingItem> topMerchants = orderItemRepository
                .findTopMerchantsByRevenue(storeId, PAID_REVENUE_STATUS_NAMES, startInstant, endExclusiveInstant, limit)
                .stream()
                .map(row -> new AdminDashboardRankingsResponse.MerchantRankingItem(
                        row.getMerchantId(),
                        row.getMerchantDisplayName(),
                        row.getUnitsSold(),
                        row.getOrderCount(),
                        scaleMoney(row.getGrossRevenue()),
                        scaleMoney(row.getMerchantEarnings()),
                        scaleMoney(row.getStoreCommissions())
                ))
                .toList();

        List<AdminDashboardRankingsResponse.ProductRankingItem> topProducts = orderItemRepository
                .findTopProductsBySales(storeId, PAID_REVENUE_STATUS_NAMES, startInstant, endExclusiveInstant, limit)
                .stream()
                .map(row -> new AdminDashboardRankingsResponse.ProductRankingItem(
                        row.getProductId(),
                        row.getSku(),
                        row.getProductName(),
                        row.getMerchantId(),
                        row.getMerchantDisplayName(),
                        row.getUnitsSold(),
                        scaleMoney(row.getGrossRevenue())
                ))
                .toList();

        return new AdminDashboardRankingsResponse(
                range.from(),
                range.to(),
                limit,
                topMerchants,
                topProducts
        );
    }

    private List<AdminDashboardSummaryResponse.DailySalesPoint> buildContinuousDailySeries(
            UUID storeId,
            LocalDate from,
            LocalDate to,
            Instant startInstant,
            Instant endExclusiveInstant
    ) {
        List<OrderRepository.DailySalesProjection> rawPoints = orderRepository.aggregateDailySeriesAr(
                storeId,
                PAID_REVENUE_STATUS_NAMES,
                startInstant,
                endExclusiveInstant
        );

        Map<LocalDate, OrderRepository.DailySalesProjection> byDate = new HashMap<>();
        for (OrderRepository.DailySalesProjection point : rawPoints) {
            byDate.put(point.getSaleDate(), point);
        }

        List<AdminDashboardSummaryResponse.DailySalesPoint> series = new ArrayList<>();
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            OrderRepository.DailySalesProjection point = byDate.get(d);
            if (point != null) {
                series.add(new AdminDashboardSummaryResponse.DailySalesPoint(
                        d,
                        point.getOrderCount(),
                        scaleMoney(point.getGrossRevenue())
                ));
            } else {
                series.add(new AdminDashboardSummaryResponse.DailySalesPoint(
                        d,
                        0L,
                        scaleMoney(BigDecimal.ZERO)
                ));
            }
        }
        return series;
    }

    private DateRange resolveAndValidateRange(LocalDate fromParam, LocalDate toParam) {
        LocalDate todayAr = ArgentinaTime.todayAr();
        LocalDate to = toParam != null ? toParam : todayAr;
        LocalDate from = fromParam != null ? fromParam : to.withDayOfMonth(1);

        if (from.isAfter(to)) {
            throw new IllegalArgumentException("La fecha 'from' no puede ser posterior a la fecha 'to'.");
        }

        long inclusiveDays = ChronoUnit.DAYS.between(from, to) + 1;
        if (inclusiveDays > MAX_RANGE_DAYS) {
            throw new IllegalArgumentException(
                    "El rango de fechas no puede superar los " + MAX_RANGE_DAYS + " días."
            );
        }

        return new DateRange(from, to);
    }

    private BigDecimal scaleMoney(BigDecimal value) {
        return (value != null ? value : BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
    }

    private record DateRange(LocalDate from, LocalDate to) {
    }
}
