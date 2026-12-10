package com.miliuna.api;

import com.miliuna.api.auth.domain.User;
import com.miliuna.api.auth.domain.UserRepository;
import com.miliuna.api.auth.service.JwtService;
import com.miliuna.api.catalog.domain.Product;
import com.miliuna.api.catalog.domain.ProductRepository;
import com.miliuna.api.merchant.domain.Merchant;
import com.miliuna.api.merchant.domain.MerchantRepository;
import com.miliuna.api.merchant.domain.StoreMerchant;
import com.miliuna.api.merchant.domain.StoreMerchantRepository;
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

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AdminProductInventoryIntegrationTest extends AbstractIntegrationTest {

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
    private JwtService jwtService;

    private MockMvc mockMvc;
    private Store defaultStore;
    private String adminToken;
    private Merchant testMerchant;
    private String skuPrefix;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();
        this.defaultStore = storeRepository.findBySlug("las-mili-y-una").orElseThrow();
        User adminUser = userRepository.findByEmailIgnoreCase("admin@lasmiliyuna.com").orElseThrow();
        this.adminToken = jwtService.generateToken(adminUser, defaultStore.getId());

        this.skuPrefix = "P" + UUID.randomUUID().toString().substring(0, 4).toUpperCase();
        Merchant m = new Merchant();
        m.setDisplayName("Emprendedor Inventario " + skuPrefix);
        this.testMerchant = merchantRepository.saveAndFlush(m);

        StoreMerchant sm = new StoreMerchant();
        sm.setStoreId(defaultStore.getId());
        sm.setMerchantId(testMerchant.getId());
        sm.setSkuPrefix(skuPrefix);
        storeMerchantRepository.saveAndFlush(sm);
    }

    @Test
    void shouldNormalizeSkuIdempotentlyCalculateSemaphoreFilterAndSoftDelete() throws Exception {
        // 1. Create product without prefix in raw SKU -> prepends {PREFIX}-
        String createPayload1 = """
                {
                  "merchantId": "%s",
                  "sku": " c1 ",
                  "name": "Taza Cerámica Roja",
                  "unitPrice": 12500.00,
                  "stockAvailable": 0,
                  "lowStockThreshold": 2
                }
                """.formatted(testMerchant.getId());

        mockMvc.perform(post("/api/v1/admin/products")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createPayload1))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sku").value(skuPrefix + "-C1"))
                .andExpect(jsonPath("$.imageStatus").value("NONE"))
                .andExpect(jsonPath("$.stockSemaphore").value("RED"));

        // 2. Create product already including prefix -> does not duplicate prefix, and with imageUrl sets PENDING_APPROVAL
        String createPayload2 = """
                {
                  "merchantId": "%s",
                  "sku": "%s-c2",
                  "name": "Taza Cerámica Amarilla",
                  "unitPrice": 14000.00,
                  "stockAvailable": 2,
                  "lowStockThreshold": 2,
                  "imageUrl": "https://cdn.example.com/taza2.jpg"
                }
                """.formatted(testMerchant.getId(), skuPrefix.toLowerCase());

        mockMvc.perform(post("/api/v1/admin/products")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createPayload2))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sku").value(skuPrefix + "-C2"))
                .andExpect(jsonPath("$.imageStatus").value("PENDING_APPROVAL"))
                .andExpect(jsonPath("$.stockSemaphore").value("YELLOW"));

        // 3. Create third product with stock > threshold -> GREEN
        String createPayload3 = """
                {
                  "merchantId": "%s",
                  "sku": "C3",
                  "name": "Plato Cerámica Verde",
                  "unitPrice": 18000.00,
                  "stockAvailable": 5,
                  "lowStockThreshold": 2
                }
                """.formatted(testMerchant.getId());

        MvcResult created3 = mockMvc.perform(post("/api/v1/admin/products")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createPayload3))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sku").value(skuPrefix + "-C3"))
                .andExpect(jsonPath("$.stockSemaphore").value("GREEN"))
                .andReturn();

        String product3Id = created3.getResponse().getContentAsString()
                .split("\"id\":\"")[1].split("\"")[0];

        // 4. Duplicate SKU in same store -> 409 Conflict
        mockMvc.perform(post("/api/v1/admin/products")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createPayload1))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        // 5. Paginated filter by merchantId and q="taza" returns 2 items
        mockMvc.perform(get("/api/v1/admin/products")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("merchantId", testMerchant.getId().toString())
                        .param("q", "taza"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2));

        // 5b. Accent-insensitive search (unaccent): "ceramica" matches "Cerámica" (all 3 items)
        mockMvc.perform(get("/api/v1/admin/products")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("merchantId", testMerchant.getId().toString())
                        .param("q", "ceramica"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(3));

        // 5c. Filter by stockSemaphore (RED / YELLOW / GREEN) and imageStatus
        mockMvc.perform(get("/api/v1/admin/products")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("merchantId", testMerchant.getId().toString())
                        .param("stockSemaphore", "RED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].sku").value(skuPrefix + "-C1"));

        mockMvc.perform(get("/api/v1/admin/products")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("merchantId", testMerchant.getId().toString())
                        .param("stockSemaphore", "YELLOW")
                        .param("imageStatus", "PENDING_APPROVAL"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].sku").value(skuPrefix + "-C2"));

        mockMvc.perform(get("/api/v1/admin/products")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("merchantId", testMerchant.getId().toString())
                        .param("stockSemaphore", "GREEN")
                        .param("imageStatus", "NONE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].sku").value(skuPrefix + "-C3"));

        // 6. Soft delete product 3 -> sets isActive=false while keeping record in DB
        mockMvc.perform(delete("/api/v1/admin/products/" + product3Id)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isActive").value(false));

        Product inDb = productRepository.findById(UUID.fromString(product3Id)).orElseThrow();
        assertThat(inDb.isActive()).isFalse();
    }

    @Test
    void shouldBatchUpdateProductsAndRollbackEntireBatchOnVersionMismatch() throws Exception {
        Product p1 = new Product();
        p1.setStoreId(defaultStore.getId());
        p1.setMerchantId(testMerchant.getId());
        p1.setSku(skuPrefix + "-B1");
        p1.setName("Item Batch 1");
        p1.setUnitPrice(new BigDecimal("10000.00"));
        p1.setStockAvailable(5);
        p1 = productRepository.saveAndFlush(p1);

        Product p2 = new Product();
        p2.setStoreId(defaultStore.getId());
        p2.setMerchantId(testMerchant.getId());
        p2.setSku(skuPrefix + "-B2");
        p2.setName("Item Batch 2");
        p2.setUnitPrice(new BigDecimal("20000.00"));
        p2.setStockAvailable(3);
        p2 = productRepository.saveAndFlush(p2);

        // 1. Successful batch update
        String validBatchPayload = """
                {
                  "items": [
                    {
                      "id": "%s",
                      "version": %d,
                      "unitPrice": 11500.00,
                      "stockAvailable": 0
                    },
                    {
                      "id": "%s",
                      "version": %d,
                      "unitPrice": 21000.00,
                      "stockAvailable": 8
                    }
                  ]
                }
                """.formatted(p1.getId(), p1.getVersion(), p2.getId(), p2.getVersion());

        mockMvc.perform(patch("/api/v1/admin/products/batch")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validBatchPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].stockSemaphore").value("RED"))
                .andExpect(jsonPath("$[1].stockSemaphore").value("GREEN"));

        Product updatedP1 = productRepository.findById(p1.getId()).orElseThrow();
        Product updatedP2 = productRepository.findById(p2.getId()).orElseThrow();
        assertThat(updatedP1.getUnitPrice()).isEqualByComparingTo("11500.00");
        assertThat(updatedP2.getStockAvailable()).isEqualTo(8);

        // 2. Stale version on 2nd product -> 409 Conflict CONCURRENCY_CONFLICT and rollback 1st product
        long staleVersionP2 = updatedP2.getVersion() - 1;
        String conflictBatchPayload = """
                {
                  "items": [
                    {
                      "id": "%s",
                      "version": %d,
                      "unitPrice": 99999.00,
                      "stockAvailable": 50
                    },
                    {
                      "id": "%s",
                      "version": %d,
                      "unitPrice": 88888.00,
                      "stockAvailable": 40
                    }
                  ]
                }
                """.formatted(updatedP1.getId(), updatedP1.getVersion(), updatedP2.getId(), staleVersionP2);

        mockMvc.perform(patch("/api/v1/admin/products/batch")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(conflictBatchPayload))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.errorCode").value("CONCURRENCY_CONFLICT"));

        Product afterRollbackP1 = productRepository.findById(p1.getId()).orElseThrow();
        assertThat(afterRollbackP1.getUnitPrice()).isEqualByComparingTo("11500.00");
        assertThat(afterRollbackP1.getStockAvailable()).isEqualTo(0);
    }
}
