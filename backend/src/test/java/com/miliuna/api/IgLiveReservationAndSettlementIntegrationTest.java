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
import com.miliuna.api.order.domain.Order;
import com.miliuna.api.order.domain.OrderRepository;
import com.miliuna.api.order.domain.OrderStatus;
import com.miliuna.api.order.job.OrderReservationExpirationScheduler;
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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class IgLiveReservationAndSettlementIntegrationTest extends AbstractIntegrationTest {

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
    private MerchantLedgerEntryRepository ledgerRepository;

    @Autowired
    private OrderReservationExpirationScheduler expirationScheduler;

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

        this.skuPrefix = "G" + UUID.randomUUID().toString().substring(0, 4).toUpperCase();
        Merchant m = new Merchant();
        m.setDisplayName("Marca IG Live " + skuPrefix);
        this.testMerchant = merchantRepository.saveAndFlush(m);

        StoreMerchant sm = new StoreMerchant();
        sm.setStoreId(defaultStore.getId());
        sm.setMerchantId(testMerchant.getId());
        sm.setSkuPrefix(skuPrefix);
        sm.setCommissionPercentage(new BigDecimal("15.00"));
        storeMerchantRepository.saveAndFlush(sm);
    }

    @Test
    void shouldCreateIgLiveReservationConsolidatingDuplicatesWithoutLedgerAndBeIgnoredByWebScheduler() throws Exception {
        Product product = saveProduct(skuPrefix + "-IG1", "Cartera Única", "10000.00", 3, ChannelVisibility.BOTH, true);
        Instant pastExpiration = Instant.now().minus(2, ChronoUnit.HOURS);

        String body = """
                {
                  "items": [
                    {"productId": "%s", "quantity": 1},
                    {"productId": "%s", "quantity": 1}
                  ],
                  "customerIgHandle": "@camila.ok",
                  "customerPhone": "+5491155551234",
                  "notes": "Apartado en vivo de jueves",
                  "reservationExpiresAt": "%s"
                }
                """.formatted(product.getId(), product.getId(), pastExpiration);

        MvcResult result = mockMvc.perform(post("/api/v1/admin/pos/reservations")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.orderNumber").value(org.hamcrest.Matchers.startsWith("IGL-")))
                .andExpect(jsonPath("$.channel").value("ONLINE_IG_LIVE"))
                .andExpect(jsonPath("$.status").value("RESERVED_IG_LIVE"))
                .andExpect(jsonPath("$.paymentMethod").doesNotExist())
                .andExpect(jsonPath("$.customerIgHandle").value("@camila.ok"))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].quantity").value(2))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        UUID orderId = UUID.fromString(json.get("id").asString());

        Product reservedProduct = productRepository.findById(product.getId()).orElseThrow();
        assertThat(reservedProduct.getStockAvailable()).isEqualTo(1);
        assertThat(reservedProduct.getStockReserved()).isEqualTo(2);
        assertThat(ledgerRepository.findByOrderId(orderId)).isEmpty();

        // Execute web expiration scheduler: must ignore RESERVED_IG_LIVE even though reservationExpiresAt is in the past
        expirationScheduler.expireOverdueReservations();

        Order afterScheduler = orderRepository.findById(orderId).orElseThrow();
        assertThat(afterScheduler.getStatus()).isEqualTo(OrderStatus.RESERVED_IG_LIVE);
        Product afterSchedulerProduct = productRepository.findById(product.getId()).orElseThrow();
        assertThat(afterSchedulerProduct.getStockReserved()).isEqualTo(2);
    }

    @Test
    void shouldRejectInvalidIgLiveReservationInputsAndWebOnlyOrInactiveProducts() throws Exception {
        Product activeProduct = saveProduct(skuPrefix + "-IG2", "Aros Plata", "5000.00", 2, ChannelVisibility.BOTH, true);
        Product webOnlyProduct = saveProduct(skuPrefix + "-IG3", "Solo Web", "5000.00", 2, ChannelVisibility.WEB_ONLY, true);
        Product inactiveProduct = saveProduct(skuPrefix + "-IG4", "Inactivo", "5000.00", 2, ChannelVisibility.BOTH, false);

        // Missing customerIgHandle and customerName -> 400
        mockMvc.perform(post("/api/v1/admin/pos/reservations")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"items":[{"productId":"%s","quantity":1}]}
                                """.formatted(activeProduct.getId())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));

        // WEB_ONLY -> 409
        mockMvc.perform(post("/api/v1/admin/pos/reservations")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"items":[{"productId":"%s","quantity":1}],"customerIgHandle":"@test"}
                                """.formatted(webOnlyProduct.getId())))
                .andExpect(status().isConflict());

        // Inactive -> 404
        mockMvc.perform(post("/api/v1/admin/pos/reservations")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"items":[{"productId":"%s","quantity":1}],"customerName":"Sofía"}
                                """.formatted(inactiveProduct.getId())))
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldConfirmIgLiveReservationToCompletedAndPaidPendingDispatchWithValidation() throws Exception {
        Product product = saveProduct(skuPrefix + "-CFM", "Collar Dorado", "10000.00", 4, ChannelVisibility.BOTH, true);

        UUID reservationImmediateId = createReservation(product.getId(), 1, "@retira.ya");
        UUID reservationShippingId = createReservation(product.getId(), 1, "@envio.luego");

        // Invalid: immediatePickup=true with SHIPPING -> 400
        mockMvc.perform(post("/api/v1/admin/orders/{orderId}/confirm-payment", reservationImmediateId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"paymentMethod":"TRANSFER_QR","fulfillmentType":"SHIPPING","immediatePickup":true}
                                """))
                .andExpect(status().isBadRequest());

        // Invalid: MERCADOPAGO -> 400
        mockMvc.perform(post("/api/v1/admin/orders/{orderId}/confirm-payment", reservationImmediateId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"paymentMethod":"MERCADOPAGO","fulfillmentType":"STORE_PICKUP","immediatePickup":true}
                                """))
                .andExpect(status().isBadRequest());

        // Valid immediate pickup -> COMPLETED + SALE_CREDIT ($8500.00 net after 15%)
        mockMvc.perform(post("/api/v1/admin/orders/{orderId}/confirm-payment", reservationImmediateId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"paymentMethod":"TRANSFER_QR","fulfillmentType":"STORE_PICKUP","immediatePickup":true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.paymentMethod").value("TRANSFER_QR"))
                .andExpect(jsonPath("$.paidAt").isNotEmpty());

        List<MerchantLedgerEntry> entries1 = ledgerRepository.findByOrderId(reservationImmediateId);
        assertThat(entries1).hasSize(1);
        assertThat(entries1.getFirst().getEntryType()).isEqualTo(LedgerEntryType.SALE_CREDIT);
        assertThat(entries1.getFirst().getAmount()).isEqualByComparingTo("8500.00");
        assertThat(entries1.getFirst().getCreatedByUserId()).isEqualTo(adminUser.getId());

        // Second confirm on already COMPLETED order -> 409 Conflict
        mockMvc.perform(post("/api/v1/admin/orders/{orderId}/confirm-payment", reservationImmediateId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"paymentMethod":"CASH","fulfillmentType":"STORE_PICKUP","immediatePickup":true}
                                """))
                .andExpect(status().isConflict());

        // Valid shipping confirm -> PAID_PENDING_DISPATCH
        mockMvc.perform(post("/api/v1/admin/orders/{orderId}/confirm-payment", reservationShippingId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"paymentMethod":"CASH","fulfillmentType":"SHIPPING","immediatePickup":false}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAID_PENDING_DISPATCH"))
                .andExpect(jsonPath("$.fulfillmentType").value("SHIPPING"));

        Product updated = productRepository.findById(product.getId()).orElseThrow();
        assertThat(updated.getStockAvailable()).isEqualTo(2);
        assertThat(updated.getStockReserved()).isEqualTo(0);
    }

    private UUID createReservation(UUID productId, int qty, String igHandle) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/admin/pos/reservations")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"items":[{"productId":"%s","quantity":%d}],"customerIgHandle":"%s"}
                                """.formatted(productId, qty, igHandle)))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asString());
    }

    private Product saveProduct(
            String sku,
            String name,
            String price,
            int stockAvailable,
            ChannelVisibility visibility,
            boolean active
    ) {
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
        p.setChannelVisibility(visibility);
        p.setActive(active);
        return productRepository.saveAndFlush(p);
    }
}
