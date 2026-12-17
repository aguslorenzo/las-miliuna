package com.miliuna.api;

import com.miliuna.api.auth.domain.User;
import com.miliuna.api.auth.domain.UserRepository;
import com.miliuna.api.auth.service.JwtService;
import com.miliuna.api.catalog.domain.ChannelVisibility;
import com.miliuna.api.catalog.domain.Product;
import com.miliuna.api.catalog.domain.ProductRepository;
import com.miliuna.api.ledger.domain.LedgerEntryType;
import com.miliuna.api.ledger.domain.MerchantLedgerEntry;
import com.miliuna.api.ledger.domain.MerchantLedgerEntryRepository;
import com.miliuna.api.merchant.domain.Merchant;
import com.miliuna.api.merchant.domain.MerchantRepository;
import com.miliuna.api.merchant.domain.StoreMerchant;
import com.miliuna.api.merchant.domain.StoreMerchantRepository;
import com.miliuna.api.order.config.MercadoPagoProperties;
import com.miliuna.api.order.domain.Order;
import com.miliuna.api.order.domain.OrderPaymentEvent;
import com.miliuna.api.order.domain.OrderPaymentEventRepository;
import com.miliuna.api.order.domain.OrderRepository;
import com.miliuna.api.order.domain.OrderStatus;
import com.miliuna.api.order.domain.PaymentEventSource;
import com.miliuna.api.order.gateway.MercadoPagoSignatureValidator;
import com.miliuna.api.order.gateway.PaymentGatewayPort;
import com.miliuna.api.order.gateway.PaymentInfoResult;
import com.miliuna.api.order.gateway.PreferenceResult;
import com.miliuna.api.order.notification.OrderNotificationPort;
import com.miliuna.api.order.notification.OrderPaidNotificationPayload;
import com.miliuna.api.store.domain.Store;
import com.miliuna.api.store.domain.StoreRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class MercadoPagoWebhookAndLedgerIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private StoreRepository storeRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private MerchantRepository merchantRepository;

    @Autowired
    private StoreMerchantRepository storeMerchantRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private OrderPaymentEventRepository orderPaymentEventRepository;

    @Autowired
    private MerchantLedgerEntryRepository ledgerRepository;

    @Autowired
    private MercadoPagoProperties mpProperties;

    @MockitoBean
    private PaymentGatewayPort paymentGatewayPort;

    @MockitoSpyBean
    private OrderNotificationPort orderNotificationPort;

    private MockMvc mockMvc;
    private Store defaultStore;
    private Merchant merchantA;
    private Merchant merchantB;

    @BeforeEach
    void setUp() {
        reset(paymentGatewayPort, orderNotificationPort);
        this.mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();
        this.defaultStore = storeRepository.findBySlug("las-mili-y-una").orElseThrow();

        Merchant ma = new Merchant();
        ma.setDisplayName("Emprendedor A " + UUID.randomUUID());
        this.merchantA = merchantRepository.saveAndFlush(ma);

        StoreMerchant sma = new StoreMerchant();
        sma.setStoreId(defaultStore.getId());
        sma.setMerchantId(merchantA.getId());
        sma.setSkuPrefix("MA" + UUID.randomUUID().toString().substring(0, 4).toUpperCase());
        sma.setCommissionPercentage(new BigDecimal("10.00"));
        storeMerchantRepository.saveAndFlush(sma);

        Merchant mb = new Merchant();
        mb.setDisplayName("Emprendedor B " + UUID.randomUUID());
        this.merchantB = merchantRepository.saveAndFlush(mb);

        StoreMerchant smb = new StoreMerchant();
        smb.setStoreId(defaultStore.getId());
        smb.setMerchantId(merchantB.getId());
        smb.setSkuPrefix("MB" + UUID.randomUUID().toString().substring(0, 4).toUpperCase());
        smb.setCommissionPercentage(new BigDecimal("0.00"));
        storeMerchantRepository.saveAndFlush(smb);
    }

    @Test
    void shouldIgnoreNonPaymentWebhookTopicsWith200OkWithoutCallingPaymentApi() throws Exception {
        mockMvc.perform(post("/api/v1/public/webhooks/mercadopago")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "type": "merchant_order",
                                  "data": { "id": "999111" }
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OK"));

        verify(paymentGatewayPort, never()).getPaymentInfo(any());
    }

    @Test
    void shouldRejectWebhookWith401WhenHmacSignatureIsMissingOrInvalid() throws Exception {
        mockMvc.perform(post("/api/v1/public/webhooks/mercadopago")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "type": "payment",
                                  "data": { "id": "123456789" }
                                }
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.errorCode").value("INVALID_WEBHOOK_SIGNATURE"));

        mockMvc.perform(post("/api/v1/public/webhooks/mercadopago")
                        .header("x-signature", "ts=1733000000,v1=invalidhmac0000")
                        .header("x-request-id", "req-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "type": "payment",
                                  "data": { "id": "123456789" }
                                }
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("INVALID_WEBHOOK_SIGNATURE"));

        verify(paymentGatewayPort, never()).getPaymentInfo(any());
    }

    @Test
    void shouldRejectPaymentWith409WhenAmountOrCurrencyDoesNotMatchOrder() throws Exception {
        Product product = createProduct(merchantA.getId(), 1, new BigDecimal("10000.00"));
        UUID orderId = createPendingOrderViaCheckout(List.of(product));

        String paymentId = "MP-MISMATCH-" + UUID.randomUUID();
        when(paymentGatewayPort.getPaymentInfo(paymentId))
                .thenReturn(new PaymentInfoResult(
                        paymentId,
                        "approved",
                        orderId.toString(),
                        new BigDecimal("5000.00"),
                        "ARS"
                ));

        mockMvc.perform(post("/api/v1/public/webhooks/mercadopago")
                        .header("x-signature", buildValidSignature(paymentId, "req-mismatch"))
                        .header("x-request-id", "req-mismatch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "type": "payment",
                                  "data": { "id": "%s" }
                                }
                                """.formatted(paymentId)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.errorCode").value("BUSINESS_CONFLICT"));

        Order unchangedOrder = orderRepository.findById(orderId).orElseThrow();
        assertThat(unchangedOrder.getStatus()).isEqualTo(OrderStatus.PENDING_PAYMENT);
        assertThat(ledgerRepository.findByOrderId(orderId)).isEmpty();
    }

    @Test
    void shouldApprovePaymentSettleNetMerchantLedgerIdempotentlyAndDispatchPostCommitNotificationDto() throws Exception {
        // Merchant A has 10% commission (10,000 -> net 9,000). Merchant B has 0% commission (5,000 -> net 5,000).
        Product productA = createProduct(merchantA.getId(), 1, new BigDecimal("10000.00"));
        Product productB = createProduct(merchantB.getId(), 1, new BigDecimal("5000.00"));

        UUID orderId = createPendingOrderViaCheckout(List.of(productA, productB));
        String paymentId = "MP-OK-" + UUID.randomUUID();

        when(paymentGatewayPort.getPaymentInfo(paymentId))
                .thenReturn(new PaymentInfoResult(
                        paymentId,
                        "approved",
                        orderId.toString(),
                        new BigDecimal("15000.00"),
                        "ARS"
                ));

        String webhookBody = """
                {
                  "action": "payment.created",
                  "type": "payment",
                  "data": { "id": "%s" }
                }
                """.formatted(paymentId);

        // First webhook delivery -> processes payment
        mockMvc.perform(post("/api/v1/public/webhooks/mercadopago")
                        .header("x-signature", buildValidSignature(paymentId, "req-ok-1"))
                        .header("x-request-id", "req-ok-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(webhookBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OK"));

        Order paidOrder = orderRepository.findById(orderId).orElseThrow();
        assertThat(paidOrder.getStatus()).isEqualTo(OrderStatus.PAID_PENDING_DISPATCH);
        assertThat(paidOrder.getMpPaymentId()).isEqualTo(paymentId);
        assertThat(paidOrder.getPaidAt()).isNotNull();

        Product afterA = productRepository.findById(productA.getId()).orElseThrow();
        assertThat(afterA.getStockAvailable()).isEqualTo(0);
        assertThat(afterA.getStockReserved()).isEqualTo(0);

        Product afterB = productRepository.findById(productB.getId()).orElseThrow();
        assertThat(afterB.getStockAvailable()).isEqualTo(0);
        assertThat(afterB.getStockReserved()).isEqualTo(0);

        List<MerchantLedgerEntry> entries = ledgerRepository.findByOrderId(orderId);
        assertThat(entries).hasSize(2);

        MerchantLedgerEntry entryA = entries.stream()
                .filter(e -> e.getMerchantId().equals(merchantA.getId()))
                .findFirst().orElseThrow();
        assertThat(entryA.getEntryType()).isEqualTo(LedgerEntryType.SALE_CREDIT);
        assertThat(entryA.getAmount()).isEqualByComparingTo("9000.00");

        MerchantLedgerEntry entryB = entries.stream()
                .filter(e -> e.getMerchantId().equals(merchantB.getId()))
                .findFirst().orElseThrow();
        assertThat(entryB.getEntryType()).isEqualTo(LedgerEntryType.SALE_CREDIT);
        assertThat(entryB.getAmount()).isEqualByComparingTo("5000.00");

        ArgumentCaptor<OrderPaidNotificationPayload> captor = ArgumentCaptor.forClass(OrderPaidNotificationPayload.class);
        verify(orderNotificationPort, times(1)).notifyOrderPaid(captor.capture());
        assertThat(captor.getValue().orderId()).isEqualTo(orderId);
        assertThat(captor.getValue().mpPaymentId()).isEqualTo(paymentId);
        assertThat(captor.getValue().items()).hasSize(2);

        // Second duplicate webhook delivery -> strict idempotency no-op
        mockMvc.perform(post("/api/v1/public/webhooks/mercadopago")
                        .header("x-signature", buildValidSignature(paymentId, "req-ok-2"))
                        .header("x-request-id", "req-ok-2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(webhookBody))
                .andExpect(status().isOk());

        assertThat(ledgerRepository.findByOrderId(orderId)).hasSize(2);
        verify(orderNotificationPort, times(1)).notifyOrderPaid(any());
    }

    @Test
    void shouldAutoRecoverLatePaymentWhenExpiredOrderStillHasStockAvailableCase3A() throws Exception {
        Product product = createProduct(merchantA.getId(), 1, new BigDecimal("20000.00"));
        UUID orderId = createPendingOrderViaCheckout(List.of(product));

        // Simulate TTL job having expired the order and released stock back to stock_available = 1
        Order order = orderRepository.findById(orderId).orElseThrow();
        order.setStatus(OrderStatus.EXPIRED);
        orderRepository.saveAndFlush(order);

        Product released = productRepository.findById(product.getId()).orElseThrow();
        released.setStockReserved(0);
        released.setStockAvailable(1);
        productRepository.saveAndFlush(released);

        String latePaymentId = "MP-LATE-3A-" + UUID.randomUUID();
        when(paymentGatewayPort.getPaymentInfo(latePaymentId))
                .thenReturn(new PaymentInfoResult(
                        latePaymentId,
                        "approved",
                        orderId.toString(),
                        new BigDecimal("20000.00"),
                        "ARS"
                ));

        mockMvc.perform(post("/api/v1/public/webhooks/mercadopago")
                        .header("x-signature", buildValidSignature(latePaymentId, "req-late-3a"))
                        .header("x-request-id", "req-late-3a")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "type": "payment",
                                  "data": { "id": "%s" }
                                }
                                """.formatted(latePaymentId)))
                .andExpect(status().isOk());

        Order recoveredOrder = orderRepository.findById(orderId).orElseThrow();
        assertThat(recoveredOrder.getStatus()).isEqualTo(OrderStatus.PAID_PENDING_DISPATCH);
        assertThat(recoveredOrder.getMpPaymentId()).isEqualTo(latePaymentId);

        Product afterRecovery = productRepository.findById(product.getId()).orElseThrow();
        assertThat(afterRecovery.getStockAvailable()).isEqualTo(0);
        assertThat(afterRecovery.getStockReserved()).isEqualTo(0);

        List<MerchantLedgerEntry> entries = ledgerRepository.findByOrderId(orderId);
        assertThat(entries).hasSize(1);
        assertThat(entries.getFirst().getAmount()).isEqualByComparingTo("18000.00");
    }

    @Test
    void shouldMarkPaidStockConflictOnLatePaymentWhenStockWasSoldInTheMeantimeCase3B() throws Exception {
        Product product = createProduct(merchantA.getId(), 1, new BigDecimal("20000.00"));
        UUID orderId = createPendingOrderViaCheckout(List.of(product));

        // Simulate TTL job having expired the order and another buyer purchasing the last unit (stock_available = 0)
        Order order = orderRepository.findById(orderId).orElseThrow();
        order.setStatus(OrderStatus.EXPIRED);
        orderRepository.saveAndFlush(order);

        Product soldOut = productRepository.findById(product.getId()).orElseThrow();
        soldOut.setStockReserved(0);
        soldOut.setStockAvailable(0);
        productRepository.saveAndFlush(soldOut);

        String lateConflictPaymentId = "MP-LATE-3B-" + UUID.randomUUID();
        when(paymentGatewayPort.getPaymentInfo(lateConflictPaymentId))
                .thenReturn(new PaymentInfoResult(
                        lateConflictPaymentId,
                        "approved",
                        orderId.toString(),
                        new BigDecimal("20000.00"),
                        "ARS"
                ));

        mockMvc.perform(post("/api/v1/public/webhooks/mercadopago")
                        .header("x-signature", buildValidSignature(lateConflictPaymentId, "req-late-3b"))
                        .header("x-request-id", "req-late-3b")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "type": "payment",
                                  "data": { "id": "%s" }
                                }
                                """.formatted(lateConflictPaymentId)))
                .andExpect(status().isOk());

        Order conflictOrder = orderRepository.findById(orderId).orElseThrow();
        assertThat(conflictOrder.getStatus()).isEqualTo(OrderStatus.PAID_STOCK_CONFLICT);
        assertThat(conflictOrder.getMpPaymentId()).isEqualTo(lateConflictPaymentId);
        assertThat(conflictOrder.getNotes()).contains("CONFLICTO DE STOCK EN PAGO TARDÍO");

        Product afterConflict = productRepository.findById(product.getId()).orElseThrow();
        assertThat(afterConflict.getStockAvailable()).isEqualTo(0);
        assertThat(afterConflict.getStockReserved()).isEqualTo(0);

        assertThat(ledgerRepository.findByOrderId(orderId)).isEmpty();
    }

    @Test
    void shouldPreservePendingReservationOnRejectedPaymentAndAllowSubsequentApprovedRetry() throws Exception {
        Product product = createProduct(merchantA.getId(), 1, new BigDecimal("11000.00"));
        UUID orderId = createPendingOrderViaCheckout(List.of(product));

        String rejectedPaymentId = "MP-REJ-" + UUID.randomUUID();
        when(paymentGatewayPort.getPaymentInfo(rejectedPaymentId))
                .thenReturn(new PaymentInfoResult(
                        rejectedPaymentId,
                        "rejected",
                        orderId.toString(),
                        new BigDecimal("11000.00"),
                        "ARS",
                        "cc_rejected_insufficient_amount",
                        "visa",
                        "credit_card"
                ));

        mockMvc.perform(post("/api/v1/public/webhooks/mercadopago")
                        .header("x-signature", buildValidSignature(rejectedPaymentId, "req-rej"))
                        .header("x-request-id", "req-rej")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "type": "payment",
                                  "data": { "id": "%s" }
                                }
                                """.formatted(rejectedPaymentId)))
                .andExpect(status().isOk());

        // Order stays PENDING_PAYMENT and stock remains reserved for retry
        Order pendingOrder = orderRepository.findById(orderId).orElseThrow();
        assertThat(pendingOrder.getStatus()).isEqualTo(OrderStatus.PENDING_PAYMENT);
        assertThat(pendingOrder.getMpPaymentStatus()).isEqualTo("rejected");
        assertThat(pendingOrder.getMpPaymentStatusDetail()).isEqualTo("cc_rejected_insufficient_amount");
        assertThat(pendingOrder.getMpPaymentMethodId()).isEqualTo("visa");

        Product stillReserved = productRepository.findById(product.getId()).orElseThrow();
        assertThat(stillReserved.getStockAvailable()).isEqualTo(0);
        assertThat(stillReserved.getStockReserved()).isEqualTo(1);

        // Customer retries with another card -> approved!
        String approvedRetryId = "MP-RETRY-OK-" + UUID.randomUUID();
        when(paymentGatewayPort.getPaymentInfo(approvedRetryId))
                .thenReturn(new PaymentInfoResult(
                        approvedRetryId,
                        "approved",
                        orderId.toString(),
                        new BigDecimal("11000.00"),
                        "ARS",
                        "accredited",
                        "master",
                        "debit_card"
                ));

        mockMvc.perform(post("/api/v1/public/webhooks/mercadopago")
                        .header("x-signature", buildValidSignature(approvedRetryId, "req-retry-ok"))
                        .header("x-request-id", "req-retry-ok")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "type": "payment",
                                  "data": { "id": "%s" }
                                }
                                """.formatted(approvedRetryId)))
                .andExpect(status().isOk());

        Order paidOrder = orderRepository.findById(orderId).orElseThrow();
        assertThat(paidOrder.getStatus()).isEqualTo(OrderStatus.PAID_PENDING_DISPATCH);
        assertThat(paidOrder.getMpPaymentId()).isEqualTo(approvedRetryId);
        assertThat(paidOrder.getMpPaymentStatus()).isEqualTo("approved");
        assertThat(paidOrder.getMpPaymentMethodId()).isEqualTo("master");

        List<OrderPaymentEvent> events = orderPaymentEventRepository.findByOrderIdOrderByCreatedAtDesc(orderId);
        assertThat(events).hasSize(2);
        assertThat(events.stream().map(OrderPaymentEvent::getMpStatus)).containsExactlyInAnyOrder("rejected", "approved");
        assertThat(ledgerRepository.findByOrderId(orderId)).hasSize(1);
    }

    @Test
    void shouldReleaseReservedStockAndCancelOrderWhenPaymentIsCancelled() throws Exception {
        Product product = createProduct(merchantA.getId(), 1, new BigDecimal("11000.00"));
        UUID orderId = createPendingOrderViaCheckout(List.of(product));

        String cancelledPaymentId = "MP-CANC-" + UUID.randomUUID();
        when(paymentGatewayPort.getPaymentInfo(cancelledPaymentId))
                .thenReturn(new PaymentInfoResult(
                        cancelledPaymentId,
                        "cancelled",
                        orderId.toString(),
                        new BigDecimal("11000.00"),
                        "ARS",
                        "by_collector",
                        "visa",
                        "credit_card"
                ));

        mockMvc.perform(post("/api/v1/public/webhooks/mercadopago")
                        .header("x-signature", buildValidSignature(cancelledPaymentId, "req-canc"))
                        .header("x-request-id", "req-canc")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "type": "payment",
                                  "data": { "id": "%s" }
                                }
                                """.formatted(cancelledPaymentId)))
                .andExpect(status().isOk());

        Order cancelledOrder = orderRepository.findById(orderId).orElseThrow();
        assertThat(cancelledOrder.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(cancelledOrder.getMpPaymentId()).isEqualTo(cancelledPaymentId);

        Product releasedProduct = productRepository.findById(product.getId()).orElseThrow();
        assertThat(releasedProduct.getStockAvailable()).isEqualTo(1);
        assertThat(releasedProduct.getStockReserved()).isEqualTo(0);
    }

    @Test
    void shouldReconcilePaymentViaPublicSyncEndpointWithShortCircuitAndCooldown() throws Exception {
        Product product = createProduct(merchantA.getId(), 1, new BigDecimal("14000.00"));
        UUID orderId = createPendingOrderViaCheckout(List.of(product));
        Order order = orderRepository.findById(orderId).orElseThrow();

        // First call: MP still has no payment -> returns PENDING_PAYMENT
        when(paymentGatewayPort.findLatestPaymentByExternalReference(orderId)).thenReturn(Optional.empty());

        mockMvc.perform(post("/api/v1/public/orders/{orderNumber}/sync-payment", order.getOrderNumber())
                        .param("token", order.getPublicAccessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.checkoutUrl").value("https://mp.test/pay"));

        // Second immediate call within cooldown -> must NOT call MP again
        mockMvc.perform(post("/api/v1/public/orders/{orderNumber}/sync-payment", order.getOrderNumber())
                        .param("token", order.getPublicAccessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"));

        verify(paymentGatewayPort, times(1)).findLatestPaymentByExternalReference(orderId);

        // Now create another order and test direct paymentId sync -> approves and short-circuits subsequent call
        Product product2 = createProduct(merchantA.getId(), 1, new BigDecimal("16000.00"));
        UUID orderId2 = createPendingOrderViaCheckout(List.of(product2));
        Order order2 = orderRepository.findById(orderId2).orElseThrow();
        String syncPaymentId = "MP-SYNC-" + UUID.randomUUID();

        when(paymentGatewayPort.getPaymentInfo(syncPaymentId))
                .thenReturn(new PaymentInfoResult(
                        syncPaymentId,
                        "approved",
                        orderId2.toString(),
                        new BigDecimal("16000.00"),
                        "ARS",
                        "accredited",
                        "account_money",
                        "account_money"
                ));

        mockMvc.perform(post("/api/v1/public/orders/{orderNumber}/sync-payment", order2.getOrderNumber())
                        .param("token", order2.getPublicAccessToken())
                        .param("paymentId", syncPaymentId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAID_PENDING_DISPATCH"))
                .andExpect(jsonPath("$.mpPaymentId").value(syncPaymentId))
                .andExpect(jsonPath("$.mpPaymentStatus").value("approved"))
                .andExpect(jsonPath("$.checkoutUrl").doesNotExist());

        // Short-circuit: already paid -> does not call gateway again
        mockMvc.perform(post("/api/v1/public/orders/{orderNumber}/sync-payment", order2.getOrderNumber())
                        .param("token", order2.getPublicAccessToken())
                        .param("paymentId", syncPaymentId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAID_PENDING_DISPATCH"));

        verify(paymentGatewayPort, times(1)).getPaymentInfo(syncPaymentId);
        List<OrderPaymentEvent> syncEvents = orderPaymentEventRepository.findByOrderIdOrderByCreatedAtDesc(orderId2);
        assertThat(syncEvents).hasSize(1);
        assertThat(syncEvents.getFirst().getEventSource()).isEqualTo(PaymentEventSource.ACTIVE_SYNC);
    }

    @Test
    void shouldAllowAdminToReconcileWebOrderPaymentAgainstMercadoPago() throws Exception {
        Product product = createProduct(merchantA.getId(), 1, new BigDecimal("19000.00"));
        UUID orderId = createPendingOrderViaCheckout(List.of(product));

        User adminUser = userRepository.findByEmailIgnoreCase("admin@lasmiliyuna.com").orElseThrow();
        String adminToken = jwtService.generateToken(adminUser, defaultStore.getId());

        String adminSyncPaymentId = "MP-ADMIN-SYNC-" + UUID.randomUUID();
        when(paymentGatewayPort.findLatestPaymentByExternalReference(orderId))
                .thenReturn(Optional.of(new PaymentInfoResult(
                        adminSyncPaymentId,
                        "approved",
                        orderId.toString(),
                        new BigDecimal("19000.00"),
                        "ARS",
                        "accredited",
                        "visa",
                        "credit_card"
                )));

        mockMvc.perform(post("/api/v1/admin/orders/{orderId}/sync-payment", orderId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAID_PENDING_DISPATCH"))
                .andExpect(jsonPath("$.mpPaymentId").value(adminSyncPaymentId))
                .andExpect(jsonPath("$.mpPaymentStatus").value("approved"))
                .andExpect(jsonPath("$.mpPaymentMethodId").value("visa"));
    }

    private UUID createPendingOrderViaCheckout(List<Product> products) throws Exception {
        when(paymentGatewayPort.createPreference(any()))
                .thenReturn(new PreferenceResult("pref-" + UUID.randomUUID(), "https://mp.test/pay"));

        String itemsJson = products.stream()
                .map(p -> "{\"productId\":\"" + p.getId() + "\",\"quantity\":1}")
                .reduce((a, b) -> a + "," + b)
                .orElseThrow();

        String payload = """
                {
                  "items": [%s],
                  "fulfillmentType": "STORE_PICKUP",
                  "customerName": "Comprador Webhook",
                  "customerPhone": "3517778899"
                }
                """.formatted(itemsJson);

        MvcResult result = mockMvc.perform(post("/api/v1/public/checkout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andReturn();

        String orderIdStr = result.getResponse().getContentAsString()
                .split("\"orderId\":\"")[1].split("\"")[0];
        return UUID.fromString(orderIdStr);
    }

    private Product createProduct(UUID merchantId, int stockAvailable, BigDecimal unitPrice) {
        Product product = new Product();
        product.setStoreId(defaultStore.getId());
        product.setMerchantId(merchantId);
        product.setSku("WBH-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        product.setName("Producto Webhook " + UUID.randomUUID().toString().substring(0, 4));
        product.setUnitPrice(unitPrice);
        product.setInitialQuantity(stockAvailable);
        product.setStockAvailable(stockAvailable);
        product.setStockReserved(0);
        product.setChannelVisibility(ChannelVisibility.BOTH);
        product.setActive(true);
        return productRepository.saveAndFlush(product);
    }

    private String buildValidSignature(String dataId, String requestId) {
        String ts = "1733000000";
        String manifest = MercadoPagoSignatureValidator.buildManifest(dataId, requestId, ts);
        String hmac = MercadoPagoSignatureValidator.computeHmacHex(mpProperties.getWebhookSecret(), manifest);
        return "ts=" + ts + ",v1=" + hmac;
    }
}
