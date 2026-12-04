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
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AdminOrderOperationsAndReversalsIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private ObjectMapper objectMapper;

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
    private JwtService jwtService;

    private MockMvc mockMvc;
    private Store defaultStore;
    private User adminUser;
    private String adminToken;
    private Merchant testMerchant;
    private String skuPrefix;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();
        this.defaultStore = storeRepository.findBySlug("las-mili-y-una").orElseThrow();
        this.adminUser = userRepository.findByEmailIgnoreCase("admin@lasmiliyuna.com").orElseThrow();
        this.adminToken = jwtService.generateToken(adminUser, defaultStore.getId());

        this.skuPrefix = "O" + UUID.randomUUID().toString().substring(0, 4).toUpperCase();
        Merchant m = new Merchant();
        m.setDisplayName("Marca Órdenes " + skuPrefix);
        this.testMerchant = merchantRepository.saveAndFlush(m);

        StoreMerchant sm = new StoreMerchant();
        sm.setStoreId(defaultStore.getId());
        sm.setMerchantId(testMerchant.getId());
        sm.setSkuPrefix(skuPrefix);
        sm.setCommissionPercentage(new BigDecimal("10.00"));
        storeMerchantRepository.saveAndFlush(sm);
    }

    @Test
    void shouldListAndFilterAdminOrdersWithOverdueFlagAndReturnDetailWithTenantIsolation() throws Exception {
        Product product = saveProduct(skuPrefix + "-INB", "Pañuelo Seda", "6000.00", 5);
        String uniqueHandle = "@overdue_" + skuPrefix.toLowerCase();

        MvcResult res = mockMvc.perform(post("/api/v1/admin/pos/reservations")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "items":[{"productId":"%s","quantity":1}],
                                  "customerIgHandle":"%s",
                                  "reservationExpiresAt":"%s"
                                }
                                """.formatted(product.getId(), uniqueHandle, Instant.now().minus(1, ChronoUnit.HOURS))))
                .andExpect(status().isCreated())
                .andReturn();

        UUID orderId = UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asString());

        mockMvc.perform(get("/api/v1/admin/orders")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("channel", "ONLINE_IG_LIVE")
                        .param("status", "RESERVED_IG_LIVE")
                        .param("q", uniqueHandle)
                        .param("from", Instant.now().minus(1, ChronoUnit.HOURS).toString())
                        .param("to", Instant.now().plus(1, ChronoUnit.HOURS).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(orderId.toString()))
                .andExpect(jsonPath("$.content[0].isReservationOverdue").value(true));

        mockMvc.perform(get("/api/v1/admin/orders/{orderId}", orderId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(orderId.toString()))
                .andExpect(jsonPath("$.isReservationOverdue").value(true))
                .andExpect(jsonPath("$.items.length()").value(1));

        // Cross-tenant order -> 404
        Store otherStore = new Store();
        otherStore.setName("Otra Tienda " + skuPrefix);
        otherStore.setSlug("otra-tienda-" + skuPrefix.toLowerCase());
        otherStore = storeRepository.saveAndFlush(otherStore);

        Order otherStoreOrder = new Order();
        otherStoreOrder.setStoreId(otherStore.getId());
        otherStoreOrder.setOrderNumber("POS-OTHER-" + skuPrefix);
        otherStoreOrder.setChannel(OrderChannel.IN_STORE);
        otherStoreOrder.setStatus(OrderStatus.COMPLETED);
        otherStoreOrder.setFulfillmentType(FulfillmentType.STORE_PICKUP);
        otherStoreOrder.setSubtotalAmount(new BigDecimal("1000.00"));
        otherStoreOrder.setTotalAmount(new BigDecimal("1000.00"));
        otherStoreOrder = orderRepository.saveAndFlush(otherStoreOrder);

        mockMvc.perform(get("/api/v1/admin/orders/{orderId}", otherStoreOrder.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldHandleValidStatusTransitionsAndResolvePaidStockConflictWithoutTouchingStockOrLedger() throws Exception {
        Product product = saveProduct(skuPrefix + "-ST", "Vela Soja", "4000.00", 3);

        // 1. Dispatch transitions: PAID_PENDING_DISPATCH -> READY_FOR_PICKUP -> COMPLETED
        Order dispatchOrder = createDirectOrder(OrderChannel.WEB, OrderStatus.PAID_PENDING_DISPATCH, product, 1);

        mockMvc.perform(patch("/api/v1/admin/orders/{orderId}/status", dispatchOrder.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"READY_FOR_PICKUP","notes":"Paquete armado en mostrador"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("READY_FOR_PICKUP"))
                .andExpect(jsonPath("$.notes").value(org.hamcrest.Matchers.containsString("Paquete armado en mostrador")));

        mockMvc.perform(patch("/api/v1/admin/orders/{orderId}/status", dispatchOrder.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"COMPLETED","notes":"Retirado por la clienta"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        // Invalid transition: COMPLETED -> SHIPPED -> 409
        mockMvc.perform(patch("/api/v1/admin/orders/{orderId}/status", dispatchOrder.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"SHIPPED"}
                                """))
                .andExpect(status().isConflict());

        // 2. PAID_STOCK_CONFLICT -> COMPLETED (must NOT modify stock or insert ledger entries)
        Order conflictCompleted = createDirectOrder(OrderChannel.WEB, OrderStatus.PAID_STOCK_CONFLICT, product, 1);
        mockMvc.perform(patch("/api/v1/admin/orders/{orderId}/status", conflictCompleted.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"COMPLETED","notes":"Se cambió por vela de otra marca"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.notes").value(org.hamcrest.Matchers.containsString("Se cambió por vela de otra marca")));

        assertThat(productRepository.findById(product.getId()).orElseThrow().getStockAvailable()).isEqualTo(3);
        assertThat(ledgerRepository.findByOrderId(conflictCompleted.getId())).isEmpty();

        // 3. PAID_STOCK_CONFLICT -> CANCELLED (must NOT modify stock or insert ledger entries)
        Order conflictCancelled = createDirectOrder(OrderChannel.WEB, OrderStatus.PAID_STOCK_CONFLICT, product, 1);
        mockMvc.perform(patch("/api/v1/admin/orders/{orderId}/status", conflictCancelled.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"CANCELLED","notes":"Se devolvió el dinero por MP"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        assertThat(productRepository.findById(product.getId()).orElseThrow().getStockAvailable()).isEqualTo(3);
        assertThat(ledgerRepository.findByOrderId(conflictCancelled.getId())).isEmpty();
    }

    @Test
    void shouldCancelAllThreeSupportedScenariosWithImmutableSaleReversalAndRejectDoubleCancel() throws Exception {
        Product product = saveProduct(skuPrefix + "-CAN", "Cuenco Cerámica", "10000.00", 5);

        // Case 1: RESERVED_IG_LIVE -> CANCELLED (releases stock_reserved, no ledger)
        MvcResult resIg = mockMvc.perform(post("/api/v1/admin/pos/reservations")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"items":[{"productId":"%s","quantity":1}],"customerIgHandle":"@cancela.reserva"}
                                """.formatted(product.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        UUID reservedOrderId = UUID.fromString(objectMapper.readTree(resIg.getResponse().getContentAsString()).get("id").asString());

        mockMvc.perform(post("/api/v1/admin/orders/{orderId}/cancel", reservedOrderId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reason":"No transfirió en 48hs"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.notes").value(org.hamcrest.Matchers.containsString("No transfirió en 48hs")));

        Product afterCase1 = productRepository.findById(product.getId()).orElseThrow();
        assertThat(afterCase1.getStockAvailable()).isEqualTo(5);
        assertThat(afterCase1.getStockReserved()).isEqualTo(0);
        assertThat(ledgerRepository.findByOrderId(reservedOrderId)).isEmpty();

        // Case 2: IN_STORE / COMPLETED -> CANCELLED (restores stock_available, inserts negative SALE_REVERSAL preserving SALE_CREDIT)
        MvcResult resPos = mockMvc.perform(post("/api/v1/admin/pos/sales")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"items":[{"productId":"%s","quantity":2}],"paymentMethod":"CASH"}
                                """.formatted(product.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        UUID posOrderId = UUID.fromString(objectMapper.readTree(resPos.getResponse().getContentAsString()).get("id").asString());
        assertThat(productRepository.findById(product.getId()).orElseThrow().getStockAvailable()).isEqualTo(3);

        mockMvc.perform(post("/api/v1/admin/orders/{orderId}/cancel", posOrderId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reason":"Error de cobro en caja"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.notes").value(org.hamcrest.Matchers.containsString("Error de cobro en caja")));

        assertThat(productRepository.findById(product.getId()).orElseThrow().getStockAvailable()).isEqualTo(5);
        List<MerchantLedgerEntry> posLedger = ledgerRepository.findByOrderId(posOrderId);
        assertThat(posLedger).hasSize(2);
        assertThat(posLedger).anySatisfy(e -> {
            assertThat(e.getEntryType()).isEqualTo(LedgerEntryType.SALE_CREDIT);
            assertThat(e.getAmount()).isEqualByComparingTo("18000.00");
        });
        assertThat(posLedger).anySatisfy(e -> {
            assertThat(e.getEntryType()).isEqualTo(LedgerEntryType.SALE_REVERSAL);
            assertThat(e.getAmount()).isEqualByComparingTo("-18000.00");
            assertThat(e.getCreatedByUserId()).isEqualTo(adminUser.getId());
            assertThat(e.getDescription()).contains("Error de cobro en caja");
        });

        // Double cancel -> 409 Conflict
        mockMvc.perform(post("/api/v1/admin/orders/{orderId}/cancel", posOrderId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isConflict());

        // Case 3: ONLINE_IG_LIVE / PAID_PENDING_DISPATCH -> CANCELLED (restores stock_available + SALE_REVERSAL)
        MvcResult resIg2 = mockMvc.perform(post("/api/v1/admin/pos/reservations")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"items":[{"productId":"%s","quantity":1}],"customerIgHandle":"@arrepentida"}
                                """.formatted(product.getId())))
                .andExpect(status().isCreated())
                .andReturn();
        UUID igPaidOrderId = UUID.fromString(objectMapper.readTree(resIg2.getResponse().getContentAsString()).get("id").asString());

        mockMvc.perform(post("/api/v1/admin/orders/{orderId}/confirm-payment", igPaidOrderId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"paymentMethod":"TRANSFER_QR","fulfillmentType":"SHIPPING","immediatePickup":false}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAID_PENDING_DISPATCH"));

        assertThat(productRepository.findById(product.getId()).orElseThrow().getStockAvailable()).isEqualTo(4);

        mockMvc.perform(post("/api/v1/admin/orders/{orderId}/cancel", igPaidOrderId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reason":"Arrepentimiento antes del despacho"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        assertThat(productRepository.findById(product.getId()).orElseThrow().getStockAvailable()).isEqualTo(5);
        List<MerchantLedgerEntry> igLedger = ledgerRepository.findByOrderId(igPaidOrderId);
        assertThat(igLedger).hasSize(2);
        assertThat(igLedger).anySatisfy(e -> {
            assertThat(e.getEntryType()).isEqualTo(LedgerEntryType.SALE_REVERSAL);
            assertThat(e.getAmount()).isEqualByComparingTo("-9000.00");
        });

        // Non-cancellable WEB COMPLETED -> 409 Conflict
        Order webCompleted = createDirectOrder(OrderChannel.WEB, OrderStatus.COMPLETED, product, 1);
        mockMvc.perform(post("/api/v1/admin/orders/{orderId}/cancel", webCompleted.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isConflict());
    }

    private Order createDirectOrder(OrderChannel channel, OrderStatus status, Product product, int qty) {
        Order order = new Order();
        order.setStoreId(defaultStore.getId());
        order.setOrderNumber("WEB-" + skuPrefix + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase());
        order.setChannel(channel);
        order.setStatus(status);
        order.setPaymentMethod(PaymentMethod.MERCADOPAGO);
        order.setFulfillmentType(FulfillmentType.STORE_PICKUP);
        order.setCustomerName("Cliente Directo");
        BigDecimal subtotal = product.getUnitPrice().multiply(BigDecimal.valueOf(qty));
        order.setSubtotalAmount(subtotal);
        order.setTotalAmount(subtotal);
        order.setPaidAt(Instant.now());
        Order saved = orderRepository.saveAndFlush(order);

        OrderItem item = new OrderItem();
        item.setOrderId(saved.getId());
        item.setProductId(product.getId());
        item.setMerchantId(product.getMerchantId());
        item.setProductNameSnapshot(product.getName());
        item.setSkuSnapshot(product.getSku());
        item.setQuantity(qty);
        item.setUnitPriceSnapshot(product.getUnitPrice());
        item.setCommissionPercentageSnapshot(new BigDecimal("10.00"));
        item.setSubtotalAmount(subtotal);
        item.setStoreCommissionAmount(new BigDecimal("400.00"));
        item.setMerchantEarningAmount(subtotal.subtract(new BigDecimal("400.00")));
        orderItemRepository.saveAndFlush(item);

        return saved;
    }

    private Product saveProduct(String sku, String name, String price, int stockAvailable) {
        Product p = new Product();
        p.setStoreId(defaultStore.getId());
        p.setMerchantId(testMerchant.getId());
        p.setSku(sku);
        p.setName(name);
        p.setUnitPrice(new BigDecimal(price));
        p.setInitialQuantity(stockAvailable);
        p.setStockAvailable(stockAvailable);
        p.setStockReserved(0);
        p.setLowStockThreshold(2);
        p.setChannelVisibility(ChannelVisibility.BOTH);
        p.setActive(true);
        return productRepository.saveAndFlush(p);
    }
}
