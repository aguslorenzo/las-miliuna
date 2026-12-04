package com.miliuna.api;

import com.miliuna.api.auth.domain.User;
import com.miliuna.api.auth.domain.UserRepository;
import com.miliuna.api.auth.service.JwtService;
import com.miliuna.api.catalog.domain.Product;
import com.miliuna.api.catalog.domain.ProductRepository;
import com.miliuna.api.ledger.domain.FeePaymentMethod;
import com.miliuna.api.ledger.domain.LedgerEntryType;
import com.miliuna.api.ledger.domain.MerchantFeePayment;
import com.miliuna.api.ledger.domain.MerchantFeePaymentRepository;
import com.miliuna.api.ledger.domain.MerchantLedgerEntry;
import com.miliuna.api.ledger.domain.MerchantLedgerEntryRepository;
import com.miliuna.api.merchant.domain.Merchant;
import com.miliuna.api.merchant.domain.MerchantRepository;
import com.miliuna.api.merchant.domain.StoreMerchant;
import com.miliuna.api.merchant.domain.StoreMerchantRepository;
import com.miliuna.api.order.domain.FulfillmentType;
import com.miliuna.api.order.domain.Order;
import com.miliuna.api.order.domain.OrderChannel;
import com.miliuna.api.order.domain.OrderItem;
import com.miliuna.api.order.domain.OrderItemRepository;
import com.miliuna.api.order.domain.OrderRepository;
import com.miliuna.api.order.domain.OrderStatus;
import com.miliuna.api.order.domain.PaymentMethod;
import com.miliuna.api.store.domain.Store;
import com.miliuna.api.store.domain.StoreRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AdminDashboardIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private StoreRepository storeRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private MerchantRepository merchantRepository;

    @Autowired
    private StoreMerchantRepository storeMerchantRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private OrderItemRepository orderItemRepository;

    @Autowired
    private MerchantLedgerEntryRepository ledgerRepository;

    @Autowired
    private MerchantFeePaymentRepository feePaymentRepository;

    @Autowired
    private JwtService jwtService;

    private MockMvc mockMvc;
    private User adminUser;
    private Store isolatedStore;
    private String storeToken;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();
        this.adminUser = userRepository.findByEmailIgnoreCase("admin@lasmiliyuna.com").orElseThrow();

        Store store = new Store();
        store.setName("Tienda Dashboard " + UUID.randomUUID().toString().substring(0, 6));
        store.setSlug("dash-" + UUID.randomUUID().toString().substring(0, 8));
        this.isolatedStore = storeRepository.saveAndFlush(store);
        this.storeToken = jwtService.generateToken(adminUser, isolatedStore.getId());
    }

    @Test
    void shouldComputeSummaryWithAr2230BoundaryZeroFilledSeriesPositiveOnlyDebtAndAlerts() throws Exception {
        Merchant merchantA = createStoreMerchant("Marca A", "25000.00", 1);
        Merchant merchantB = createStoreMerchant("Marca B", "0.00", 10);

        Product prodRed = createProduct(merchantA.getId(), "SKU-RED", "Producto Sin Stock", "10000.00", 0, 2);
        Product prodYellow = createProduct(merchantA.getId(), "SKU-YEL", "Producto Bajo Stock", "5000.00", 2, 2);
        Product prodGreen = createProduct(merchantB.getId(), "SKU-GRN", "Producto OK", "20000.00", 10, 2);

        // 1. Order paid at 2026-12-01T01:30:00Z == 2026-11-30 22:30 AR -> MUST count on 2026-11-30, NOT 2026-12-01
        Order nov30NightOrder = createOrder(
                OrderChannel.IN_STORE, OrderStatus.COMPLETED, PaymentMethod.CASH,
                "10000.00", Instant.parse("2026-12-01T01:30:00Z"), null
        );
        createOrderItem(nov30NightOrder.getId(), prodRed.getId(), merchantA.getId(), 1, "10000.00", "9000.00", "1000.00");

        // 2. Order paid on 2026-12-01 12:00 AR (COMPLETED, POS, CASH)
        Order dec01Order = createOrder(
                OrderChannel.IN_STORE, OrderStatus.COMPLETED, PaymentMethod.CASH,
                "10000.00", Instant.parse("2026-12-01T15:00:00Z"), null
        );
        createOrderItem(dec01Order.getId(), prodYellow.getId(), merchantA.getId(), 2, "10000.00", "9000.00", "1000.00");

        // 3. Order paid on 2026-12-03 18:00 AR (PAID_PENDING_DISPATCH, WEB, MERCADOPAGO)
        Order dec03Order = createOrder(
                OrderChannel.WEB, OrderStatus.PAID_PENDING_DISPATCH, PaymentMethod.MERCADOPAGO,
                "20000.00", Instant.parse("2026-12-03T21:00:00Z"), null
        );
        createOrderItem(dec03Order.getId(), prodGreen.getId(), merchantB.getId(), 1, "20000.00", "17000.00", "3000.00");

        // 4. Excluded orders inside Dec 1-3: CANCELLED, PAID_STOCK_CONFLICT, overdue RESERVED_IG_LIVE
        Order cancelledOrder = createOrder(
                OrderChannel.IN_STORE, OrderStatus.CANCELLED, PaymentMethod.CASH,
                "50000.00", Instant.parse("2026-12-02T15:00:00Z"), null
        );
        createOrderItem(cancelledOrder.getId(), prodGreen.getId(), merchantB.getId(), 1, "50000.00", "45000.00", "5000.00");

        Order conflictOrder = createOrder(
                OrderChannel.WEB, OrderStatus.PAID_STOCK_CONFLICT, PaymentMethod.MERCADOPAGO,
                "15000.00", Instant.parse("2026-12-02T16:00:00Z"), null
        );
        createOrderItem(conflictOrder.getId(), prodGreen.getId(), merchantB.getId(), 1, "15000.00", "13500.00", "1500.00");

        createOrder(
                OrderChannel.ONLINE_IG_LIVE, OrderStatus.RESERVED_IG_LIVE, null,
                "8000.00", null, Instant.now().minus(3, ChronoUnit.HOURS)
        );

        // 5. Fee payment paid on 2026-12-02 14:00 AR (adds to monthlyFeesIncome in [Dec 1..Dec 3])
        MerchantFeePayment feePayment = new MerchantFeePayment();
        feePayment.setStoreId(isolatedStore.getId());
        feePayment.setMerchantId(merchantA.getId());
        feePayment.setBillingPeriod("2026-11");
        feePayment.setAmount(new BigDecimal("25000.00"));
        feePayment.setPaymentMethod(FeePaymentMethod.TRANSFER_QR);
        feePayment.setPaidAt(Instant.parse("2026-12-02T17:00:00Z"));
        feePaymentRepository.saveAndFlush(feePayment);

        // 6. Positive-only merchant debt test: Merchant A = +50,000, Merchant B = -10,000 -> total debt MUST be 50,000
        saveLedger(merchantA.getId(), LedgerEntryType.SALE_CREDIT, "50000.00");
        saveLedger(merchantB.getId(), LedgerEntryType.MANUAL_ADJUSTMENT, "-10000.00");

        // Verify Dec 1..Dec 3 summary
        mockMvc.perform(get("/api/v1/admin/dashboard/summary")
                        .header("Authorization", "Bearer " + storeToken)
                        .param("from", "2026-12-01")
                        .param("to", "2026-12-03"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.grossRevenue").value(30000.00))
                .andExpect(jsonPath("$.orderCount").value(2))
                .andExpect(jsonPath("$.averageTicket").value(15000.00))
                .andExpect(jsonPath("$.storeCommissionsIncome").value(4000.00))
                .andExpect(jsonPath("$.monthlyFeesIncome").value(25000.00))
                .andExpect(jsonPath("$.storeOwnTotalIncome").value(29000.00))
                .andExpect(jsonPath("$.dailySeries.length()").value(3))
                .andExpect(jsonPath("$.dailySeries[0].date").value("2026-12-01"))
                .andExpect(jsonPath("$.dailySeries[0].orderCount").value(1))
                .andExpect(jsonPath("$.dailySeries[0].grossRevenue").value(10000.00))
                .andExpect(jsonPath("$.dailySeries[1].date").value("2026-12-02"))
                .andExpect(jsonPath("$.dailySeries[1].orderCount").value(0))
                .andExpect(jsonPath("$.dailySeries[1].grossRevenue").value(0.00))
                .andExpect(jsonPath("$.dailySeries[2].date").value("2026-12-03"))
                .andExpect(jsonPath("$.dailySeries[2].orderCount").value(1))
                .andExpect(jsonPath("$.dailySeries[2].grossRevenue").value(20000.00))
                .andExpect(jsonPath("$.alerts.ordersPendingDispatch").value(1))
                .andExpect(jsonPath("$.alerts.ordersWithStockConflict").value(1))
                .andExpect(jsonPath("$.alerts.overdueIgLiveReservations").value(1))
                .andExpect(jsonPath("$.alerts.redStockProducts").value(1))
                .andExpect(jsonPath("$.alerts.yellowStockProducts").value(1))
                .andExpect(jsonPath("$.alerts.totalMerchantDebt").value(50000.00));

        // Verify Nov 30 AR catches the 2026-12-01T01:30:00Z order
        mockMvc.perform(get("/api/v1/admin/dashboard/summary")
                        .header("Authorization", "Bearer " + storeToken)
                        .param("from", "2026-11-30")
                        .param("to", "2026-11-30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderCount").value(1))
                .andExpect(jsonPath("$.grossRevenue").value(10000.00));
    }

    @Test
    void shouldHandleEmptyPeriodWithZeroAverageTicketAndRejectInvalidRanges() throws Exception {
        mockMvc.perform(get("/api/v1/admin/dashboard/summary")
                        .header("Authorization", "Bearer " + storeToken)
                        .param("from", "2025-05-01")
                        .param("to", "2025-05-02"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderCount").value(0))
                .andExpect(jsonPath("$.grossRevenue").value(0.00))
                .andExpect(jsonPath("$.averageTicket").value(0.00))
                .andExpect(jsonPath("$.dailySeries.length()").value(2));

        // from > to -> 400
        mockMvc.perform(get("/api/v1/admin/dashboard/summary")
                        .header("Authorization", "Bearer " + storeToken)
                        .param("from", "2026-12-10")
                        .param("to", "2026-12-01"))
                .andExpect(status().isBadRequest());

        // Range > 366 days -> 400
        mockMvc.perform(get("/api/v1/admin/dashboard/summary")
                        .header("Authorization", "Bearer " + storeToken)
                        .param("from", "2025-01-01")
                        .param("to", "2026-01-02"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldReturnOrderedMerchantAndProductRankingsWithLimitAndExcludeCancelledOrders() throws Exception {
        Merchant merchantTop = createStoreMerchant("Marca Top", "0.00", 10);
        Merchant merchantSecond = createStoreMerchant("Marca Segunda", "0.00", 10);

        Product prodA = createProduct(merchantTop.getId(), "TOP-01", "Campera Premium", "30000.00", 10, 2);
        Product prodB = createProduct(merchantSecond.getId(), "SEC-01", "Remera Básica", "5000.00", 20, 2);

        Order paidOrder1 = createOrder(
                OrderChannel.IN_STORE, OrderStatus.COMPLETED, PaymentMethod.CASH,
                "60000.00", Instant.parse("2026-12-05T15:00:00Z"), null
        );
        createOrderItem(paidOrder1.getId(), prodA.getId(), merchantTop.getId(), 2, "60000.00", "54000.00", "6000.00");

        Order paidOrder2 = createOrder(
                OrderChannel.WEB, OrderStatus.PAID, PaymentMethod.MERCADOPAGO,
                "25000.00", Instant.parse("2026-12-06T15:00:00Z"), null
        );
        createOrderItem(paidOrder2.getId(), prodB.getId(), merchantSecond.getId(), 5, "25000.00", "22500.00", "2500.00");

        // Cancelled order with huge amount must NOT affect rankings
        Order cancelledOrder = createOrder(
                OrderChannel.WEB, OrderStatus.CANCELLED, PaymentMethod.MERCADOPAGO,
                "999000.00", Instant.parse("2026-12-06T16:00:00Z"), null
        );
        createOrderItem(cancelledOrder.getId(), prodB.getId(), merchantSecond.getId(), 99, "999000.00", "900000.00", "99000.00");

        // Full rankings (default limit 10)
        mockMvc.perform(get("/api/v1/admin/dashboard/rankings")
                        .header("Authorization", "Bearer " + storeToken)
                        .param("from", "2026-12-01")
                        .param("to", "2026-12-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.limit").value(10))
                .andExpect(jsonPath("$.topMerchants.length()").value(2))
                .andExpect(jsonPath("$.topMerchants[0].merchantId").value(merchantTop.getId().toString()))
                .andExpect(jsonPath("$.topMerchants[0].grossRevenue").value(60000.00))
                .andExpect(jsonPath("$.topMerchants[1].merchantId").value(merchantSecond.getId().toString()))
                .andExpect(jsonPath("$.topMerchants[1].grossRevenue").value(25000.00))
                .andExpect(jsonPath("$.topProducts.length()").value(2))
                .andExpect(jsonPath("$.topProducts[0].productId").value(prodB.getId().toString()))
                .andExpect(jsonPath("$.topProducts[0].unitsSold").value(5))
                .andExpect(jsonPath("$.topProducts[1].productId").value(prodA.getId().toString()))
                .andExpect(jsonPath("$.topProducts[1].unitsSold").value(2));

        // Limit=1 caps both lists
        mockMvc.perform(get("/api/v1/admin/dashboard/rankings")
                        .header("Authorization", "Bearer " + storeToken)
                        .param("from", "2026-12-01")
                        .param("to", "2026-12-31")
                        .param("limit", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.limit").value(1))
                .andExpect(jsonPath("$.topMerchants.length()").value(1))
                .andExpect(jsonPath("$.topProducts.length()").value(1));
    }

    private Merchant createStoreMerchant(String name, String monthlyRent, Integer dueDay) {
        String prefix = "D" + UUID.randomUUID().toString().substring(0, 4).toUpperCase();
        Merchant m = new Merchant();
        m.setDisplayName(name + " " + prefix);
        m = merchantRepository.saveAndFlush(m);

        StoreMerchant sm = new StoreMerchant();
        sm.setStoreId(isolatedStore.getId());
        sm.setMerchantId(m.getId());
        sm.setSkuPrefix(prefix);
        sm.setCommissionPercentage(new BigDecimal("10.00"));
        sm.setMonthlyRentAmount(new BigDecimal(monthlyRent));
        sm.setFeeDueDay(dueDay);
        sm.setActive(true);
        storeMerchantRepository.saveAndFlush(sm);
        return m;
    }

    private Product createProduct(UUID merchantId, String sku, String name, String price, int stock, int threshold) {
        Product p = new Product();
        p.setStoreId(isolatedStore.getId());
        p.setMerchantId(merchantId);
        p.setSku(sku + "-" + UUID.randomUUID().toString().substring(0, 4));
        p.setName(name);
        p.setUnitPrice(new BigDecimal(price));
        p.setInitialQuantity(Math.max(stock, 1));
        p.setStockAvailable(stock);
        p.setLowStockThreshold(threshold);
        p.setActive(true);
        return productRepository.saveAndFlush(p);
    }

    private Order createOrder(
            OrderChannel channel,
            OrderStatus status,
            PaymentMethod paymentMethod,
            String total,
            Instant paidAt,
            Instant reservationExpiresAt
    ) {
        Order o = new Order();
        o.setStoreId(isolatedStore.getId());
        o.setOrderNumber("ORD-" + UUID.randomUUID().toString().substring(0, 8));
        o.setChannel(channel);
        o.setStatus(status);
        o.setPaymentMethod(paymentMethod);
        o.setFulfillmentType(FulfillmentType.STORE_PICKUP);
        o.setSubtotalAmount(new BigDecimal(total));
        o.setTotalAmount(new BigDecimal(total));
        o.setPaidAt(paidAt);
        o.setReservationExpiresAt(reservationExpiresAt);
        o.setPublicAccessToken(UUID.randomUUID().toString().replace("-", ""));
        return orderRepository.saveAndFlush(o);
    }

    private void createOrderItem(
            UUID orderId,
            UUID productId,
            UUID merchantId,
            int qty,
            String subtotal,
            String merchantEarning,
            String storeCommission
    ) {
        OrderItem item = new OrderItem();
        item.setOrderId(orderId);
        item.setProductId(productId);
        item.setMerchantId(merchantId);
        item.setProductNameSnapshot("Producto Snapshot");
        item.setSkuSnapshot("SKU-SNAP");
        item.setQuantity(qty);
        item.setUnitPriceSnapshot(new BigDecimal(subtotal));
        item.setCommissionPercentageSnapshot(new BigDecimal("10.00"));
        item.setSubtotalAmount(new BigDecimal(subtotal));
        item.setMerchantEarningAmount(new BigDecimal(merchantEarning));
        item.setStoreCommissionAmount(new BigDecimal(storeCommission));
        orderItemRepository.saveAndFlush(item);
    }

    private void saveLedger(UUID merchantId, LedgerEntryType type, String amount) {
        MerchantLedgerEntry e = new MerchantLedgerEntry();
        e.setStoreId(isolatedStore.getId());
        e.setMerchantId(merchantId);
        e.setEntryType(type);
        e.setAmount(new BigDecimal(amount));
        e.setDescription("Movimiento test dashboard");
        ledgerRepository.saveAndFlush(e);
    }
}
