package com.miliuna.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.miliuna.api.auth.domain.User;
import com.miliuna.api.auth.domain.UserRepository;
import com.miliuna.api.auth.service.JwtService;
import com.miliuna.api.catalog.domain.CategoryRepository;
import com.miliuna.api.catalog.domain.Product;
import com.miliuna.api.catalog.domain.ProductRepository;
import com.miliuna.api.common.seed.DemoDataSeeder;
import com.miliuna.api.common.time.ArgentinaTime;
import com.miliuna.api.ledger.domain.MerchantFeePaymentRepository;
import com.miliuna.api.merchant.domain.Merchant;
import com.miliuna.api.merchant.domain.MerchantRepository;
import com.miliuna.api.merchant.domain.StoreMerchant;
import com.miliuna.api.merchant.domain.StoreMerchantRepository;
import com.miliuna.api.order.domain.OrderRepository;
import com.miliuna.api.store.domain.ShippingZoneRepository;
import com.miliuna.api.store.domain.Store;
import com.miliuna.api.store.domain.StoreRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("demo")
@TestPropertySource(properties = {
        "app.demo.enabled=true",
        "app.mercadopago.mode=demo"
})
class DemoModeIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private DemoDataSeeder demoDataSeeder;

    @Autowired
    private StoreRepository storeRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private ShippingZoneRepository shippingZoneRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private MerchantFeePaymentRepository feePaymentRepository;

    @Autowired
    private StoreMerchantRepository storeMerchantRepository;

    @Autowired
    private MerchantRepository merchantRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JwtService jwtService;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();
    }

    @Test
    void shouldSeedDemoDataIdempotentlyAndSimulateApprovedAndRejectedPayments() throws Exception {
        Store defaultStore = storeRepository.findBySlug("las-mili-y-una").orElseThrow();

        long categoriesBefore = categoryRepository.findByStoreIdOrderByNameAsc(defaultStore.getId()).size();
        long productsBefore = productRepository.findByStoreId(defaultStore.getId()).size();
        long zonesBefore = shippingZoneRepository.findByStoreIdOrderByPriorityDescNameAsc(defaultStore.getId()).size();
        long ordersBefore = orderRepository.count();
        String currentPeriod = ArgentinaTime.currentYearMonthAr().toString();
        long feesBefore = feePaymentRepository.findByStoreIdAndBillingPeriod(defaultStore.getId(), currentPeriod).size();

        assertThat(categoriesBefore).isGreaterThanOrEqualTo(5);
        assertThat(productsBefore).isGreaterThanOrEqualTo(12);
        assertThat(zonesBefore).isGreaterThanOrEqualTo(4);
        assertThat(ordersBefore).isGreaterThanOrEqualTo(10);
        assertThat(feesBefore).isGreaterThanOrEqualTo(2);

        List<Product> seededProducts = productRepository.findByStoreId(defaultStore.getId());
        assertThat(seededProducts).anyMatch(p -> p.getStockAvailable() == 0);
        assertThat(seededProducts).anyMatch(p -> p.getStockAvailable() == 1);

        // Verify contactPhone backfill when an existing demo merchant has null contactPhone
        StoreMerchant anaSm = storeMerchantRepository.findByStoreIdAndSkuPrefixIgnoreCase(defaultStore.getId(), "ANA")
                .orElseThrow();
        Merchant anaMerchant = merchantRepository.findById(anaSm.getMerchantId()).orElseThrow();
        assertThat(anaMerchant.getContactPhone()).isNotBlank();
        anaMerchant.setContactPhone(null);
        merchantRepository.saveAndFlush(anaMerchant);

        // Running the seeder a second time must be idempotent and backfill missing contactPhone
        demoDataSeeder.seedDemoData();
        assertThat(categoryRepository.findByStoreIdOrderByNameAsc(defaultStore.getId()).size()).isEqualTo(categoriesBefore);
        assertThat(productRepository.findByStoreId(defaultStore.getId()).size()).isEqualTo(productsBefore);
        assertThat(shippingZoneRepository.findByStoreIdOrderByPriorityDescNameAsc(defaultStore.getId()).size()).isEqualTo(zonesBefore);
        assertThat(orderRepository.count()).isEqualTo(ordersBefore);
        assertThat(feePaymentRepository.findByStoreIdAndBillingPeriod(defaultStore.getId(), currentPeriod).size()).isEqualTo(feesBefore);
        assertThat(merchantRepository.findById(anaSm.getMerchantId()).orElseThrow().getContactPhone()).isNotBlank();

        // Verify admin dashboard summary and fees expose realistic non-empty demo metrics
        User adminUser = userRepository.findByEmailIgnoreCase("admin@lasmiliyuna.com").orElseThrow();
        String adminToken = jwtService.generateToken(adminUser, defaultStore.getId());

        MvcResult summaryResult = mockMvc.perform(get("/api/v1/admin/dashboard/summary")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode summaryJson = objectMapper.readTree(summaryResult.getResponse().getContentAsString());
        assertThat(new BigDecimal(summaryJson.get("grossRevenue").asText())).isGreaterThan(BigDecimal.ZERO);
        assertThat(summaryJson.get("orderCount").asLong()).isGreaterThanOrEqualTo(9);
        assertThat(new BigDecimal(summaryJson.get("storeCommissionsIncome").asText())).isGreaterThan(BigDecimal.ZERO);
        assertThat(new BigDecimal(summaryJson.get("monthlyFeesIncome").asText())).isGreaterThanOrEqualTo(new BigDecimal("50000.00"));
        assertThat(summaryJson.get("salesByChannel").size()).isEqualTo(3);
        assertThat(summaryJson.get("salesByPaymentMethod").size()).isEqualTo(4);
        assertThat(new BigDecimal(summaryJson.get("alerts").get("totalMerchantDebt").asText())).isGreaterThan(BigDecimal.ZERO);
        assertThat(summaryJson.get("alerts").get("ordersPendingDispatch").asLong()).isGreaterThanOrEqualTo(2);
        assertThat(summaryJson.get("alerts").get("overdueIgLiveReservations").asLong()).isGreaterThanOrEqualTo(1);

        MvcResult feesResult = mockMvc.perform(get("/api/v1/admin/fees")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode feesJson = objectMapper.readTree(feesResult.getResponse().getContentAsString());
        assertThat(feesJson.size()).isGreaterThanOrEqualTo(5);
        long paidFeesCount = 0;
        long unpaidFeesCount = 0;
        for (JsonNode feeNode : feesJson) {
            assertThat(feeNode.get("contactPhone").asText()).isNotBlank();
            if ("PAID".equals(feeNode.get("status").asText())) {
                paidFeesCount++;
            } else {
                unpaidFeesCount++;
            }
        }
        assertThat(paidFeesCount).isGreaterThanOrEqualTo(2);
        assertThat(unpaidFeesCount).isGreaterThanOrEqualTo(3);

        Product targetProduct = productRepository.findByStoreIdAndSkuIgnoreCase(defaultStore.getId(), "ANA-TAZ02")
                .orElseThrow();
        int initialStock = targetProduct.getStockAvailable();

        String checkoutPayload = """
                {
                  "items": [
                    { "productId": "%s", "quantity": 1 }
                  ],
                  "fulfillmentType": "STORE_PICKUP",
                  "customerName": "Camila Demo",
                  "customerPhone": "2494123456",
                  "customerEmail": "camila@example.com"
                }
                """.formatted(targetProduct.getId());

        // 1. Checkout + approve
        MvcResult checkoutResult = mockMvc.perform(post("/api/v1/public/checkout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(checkoutPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.checkoutUrl", containsString("/checkout/return?orderNumber=")))
                .andExpect(jsonPath("$.checkoutUrl", containsString("&demo=true")))
                .andReturn();

        JsonNode checkoutJson = objectMapper.readTree(checkoutResult.getResponse().getContentAsString());
        String orderNumber = checkoutJson.get("orderNumber").asText();
        String token = checkoutJson.get("publicAccessToken").asText();

        // Wrong token must fail with 404
        mockMvc.perform(post("/api/v1/public/demo/orders/" + orderNumber + "/simulate-payment")
                        .param("token", "wrong-token")
                        .param("outcome", "approved"))
                .andExpect(status().isNotFound());

        // Approve payment in demo mode
        mockMvc.perform(post("/api/v1/public/demo/orders/" + orderNumber + "/simulate-payment")
                        .param("token", token)
                        .param("outcome", "approved"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAID_PENDING_DISPATCH"))
                .andExpect(jsonPath("$.whatsappUrl", startsWith("https://wa.me/")));

        Product afterApprove = productRepository.findById(targetProduct.getId()).orElseThrow();
        assertThat(afterApprove.getStockAvailable()).isEqualTo(initialStock - 1);

        // 2. Checkout + reject restores stock
        MvcResult checkoutResult2 = mockMvc.perform(post("/api/v1/public/checkout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(checkoutPayload))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode checkoutJson2 = objectMapper.readTree(checkoutResult2.getResponse().getContentAsString());
        String orderNumber2 = checkoutJson2.get("orderNumber").asText();
        String token2 = checkoutJson2.get("publicAccessToken").asText();

        mockMvc.perform(post("/api/v1/public/demo/orders/" + orderNumber2 + "/simulate-payment")
                        .param("token", token2)
                        .param("outcome", "rejected"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        Product afterReject = productRepository.findById(targetProduct.getId()).orElseThrow();
        assertThat(afterReject.getStockAvailable()).isEqualTo(initialStock - 1);
    }
}
