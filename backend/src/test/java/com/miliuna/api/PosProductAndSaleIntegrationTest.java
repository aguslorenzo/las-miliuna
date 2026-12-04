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
import com.miliuna.api.store.domain.OperationalMode;
import com.miliuna.api.store.domain.Store;
import com.miliuna.api.store.domain.StoreRepository;
import org.junit.jupiter.api.AfterEach;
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
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PosProductAndSaleIntegrationTest extends AbstractIntegrationTest {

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

        this.skuPrefix = "S" + UUID.randomUUID().toString().substring(0, 4).toUpperCase();
        Merchant m = new Merchant();
        m.setDisplayName("Marca POS " + skuPrefix);
        this.testMerchant = merchantRepository.saveAndFlush(m);

        StoreMerchant sm = new StoreMerchant();
        sm.setStoreId(defaultStore.getId());
        sm.setMerchantId(testMerchant.getId());
        sm.setSkuPrefix(skuPrefix);
        sm.setCommissionPercentage(new BigDecimal("10.00"));
        storeMerchantRepository.saveAndFlush(sm);
    }

    @AfterEach
    void restoreStoreMode() {
        Store reloaded = storeRepository.findById(defaultStore.getId()).orElseThrow();
        if (reloaded.getOperationalMode() != OperationalMode.ONLINE_OPEN) {
            reloaded.setOperationalMode(OperationalMode.ONLINE_OPEN);
            storeRepository.saveAndFlush(reloaded);
        }
    }

    @Test
    void shouldSearchPosProductsExcludingWebOnlyAndInactiveAndSupportNormalizedSku() throws Exception {
        Product bothProduct = saveProduct(skuPrefix + "-001", "Vela Aromática POS", "5000.00", 5, ChannelVisibility.BOTH, true);
        Product posOnlyProduct = saveProduct(skuPrefix + "-002", "Taza Cerámica POS", "3500.00", 1, ChannelVisibility.POS_ONLY, true);
        saveProduct(skuPrefix + "-003", "Cuadro Web Exclusivo", "8000.00", 4, ChannelVisibility.WEB_ONLY, true);
        saveProduct(skuPrefix + "-004", "Producto Inactivo POS", "2000.00", 4, ChannelVisibility.BOTH, false);

        mockMvc.perform(get("/api/v1/admin/pos/products")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("merchantId", testMerchant.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[?(@.sku == '" + bothProduct.getSku() + "')].stockSemaphore").value("GREEN"))
                .andExpect(jsonPath("$.content[?(@.sku == '" + posOnlyProduct.getSku() + "')].stockSemaphore").value("YELLOW"))
                .andExpect(jsonPath("$.content[?(@.sku == '" + bothProduct.getSku() + "')].merchantName").value(testMerchant.getDisplayName()));

        mockMvc.perform(get("/api/v1/admin/pos/products")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("sku", "  " + bothProduct.getSku().toLowerCase() + "  "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(bothProduct.getId().toString()));
    }

    @Test
    void shouldCreatePosSaleConsolidatingDuplicatesDeductingStockAndCreditingNetLedger() throws Exception {
        Product product = saveProduct(skuPrefix + "-SALE1", "Mate Artesanal", "10000.00", 3, ChannelVisibility.BOTH, true);

        String body = """
                {
                  "items": [
                    {"productId": "%s", "quantity": 1},
                    {"productId": "%s", "quantity": 1}
                  ],
                  "paymentMethod": "CASH",
                  "customerName": "Lucía",
                  "notes": "Compra en efectivo"
                }
                """.formatted(product.getId(), product.getId());

        MvcResult result = mockMvc.perform(post("/api/v1/admin/pos/sales")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.orderNumber").value(org.hamcrest.Matchers.startsWith("POS-")))
                .andExpect(jsonPath("$.channel").value("IN_STORE"))
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.paymentMethod").value("CASH"))
                .andExpect(jsonPath("$.fulfillmentType").value("STORE_PICKUP"))
                .andExpect(jsonPath("$.subtotalAmount").value(20000.00))
                .andExpect(jsonPath("$.totalAmount").value(20000.00))
                .andExpect(jsonPath("$.paidAt").isNotEmpty())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].quantity").value(2))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        UUID orderId = UUID.fromString(json.get("id").asString());

        Product updatedProduct = productRepository.findById(product.getId()).orElseThrow();
        assertThat(updatedProduct.getStockAvailable()).isEqualTo(1);
        assertThat(updatedProduct.getStockReserved()).isEqualTo(0);

        List<MerchantLedgerEntry> entries = ledgerRepository.findByOrderId(orderId);
        assertThat(entries).hasSize(1);
        assertThat(entries.getFirst().getEntryType()).isEqualTo(LedgerEntryType.SALE_CREDIT);
        assertThat(entries.getFirst().getAmount()).isEqualByComparingTo("18000.00");
        assertThat(entries.getFirst().getCreatedByUserId()).isEqualTo(adminUser.getId());
    }

    @Test
    void shouldRejectWebOnlyInsufficientStockAndMercadoPagoInPosSale() throws Exception {
        Product webOnly = saveProduct(skuPrefix + "-WEB1", "Solo Web", "4000.00", 5, ChannelVisibility.WEB_ONLY, true);
        Product lowStock = saveProduct(skuPrefix + "-LOW1", "Última Unidad", "4000.00", 1, ChannelVisibility.BOTH, true);

        mockMvc.perform(post("/api/v1/admin/pos/sales")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"items":[{"productId":"%s","quantity":1}],"paymentMethod":"CARD"}
                                """.formatted(webOnly.getId())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("BUSINESS_CONFLICT"));

        mockMvc.perform(post("/api/v1/admin/pos/sales")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"items":[{"productId":"%s","quantity":2}],"paymentMethod":"TRANSFER_QR"}
                                """.formatted(lowStock.getId())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("BUSINESS_CONFLICT"));

        mockMvc.perform(post("/api/v1/admin/pos/sales")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"items":[{"productId":"%s","quantity":1}],"paymentMethod":"MERCADOPAGO"}
                                """.formatted(lowStock.getId())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
    }

    @Test
    void shouldOperatePosNormallyWhenStoreIsInPosOpenWebPausedMode() throws Exception {
        defaultStore.setOperationalMode(OperationalMode.POS_OPEN_WEB_PAUSED);
        storeRepository.saveAndFlush(defaultStore);

        Product product = saveProduct(skuPrefix + "-PAUSED", "Cuaderno Mostrador", "2500.00", 2, ChannelVisibility.POS_ONLY, true);

        mockMvc.perform(get("/api/v1/admin/pos/products")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("sku", product.getSku()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        mockMvc.perform(post("/api/v1/admin/pos/sales")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"items":[{"productId":"%s","quantity":1}],"paymentMethod":"TRANSFER_QR"}
                                """.formatted(product.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("COMPLETED"));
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
