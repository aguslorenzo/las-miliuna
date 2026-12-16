package com.miliuna.api;

import com.miliuna.api.auth.domain.User;
import com.miliuna.api.auth.domain.UserRepository;
import com.miliuna.api.auth.service.JwtService;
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

import java.util.UUID;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AdminMerchantAndCategoryIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private StoreRepository storeRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JwtService jwtService;

    private MockMvc mockMvc;
    private String adminToken;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();
        Store defaultStore = storeRepository.findBySlug("las-mili-y-una").orElseThrow();
        User adminUser = userRepository.findByEmailIgnoreCase("admin@lasmiliyuna.com").orElseThrow();
        this.adminToken = jwtService.generateToken(adminUser, defaultStore.getId());
    }

    @Test
    void shouldCreateNormalizeUpdateAndRejectDuplicateSkuPrefixInAdminMerchants() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 4).toUpperCase();
        String rawPrefix = " t3" + suffix + "--- ";
        String expectedPrefix = "T3" + suffix;

        String createPayload = """
                {
                  "brandName": "Taller 3 Cerámica",
                  "skuPrefix": "%s",
                  "contactPhone": "1122334455",
                  "monthlySpaceFee": 45000.00,
                  "feeDueDay": 10
                }
                """.formatted(rawPrefix);

        MvcResult created = mockMvc.perform(post("/api/v1/admin/merchants")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.brandName").value("Taller 3 Cerámica"))
                .andExpect(jsonPath("$.skuPrefix").value(expectedPrefix))
                .andExpect(jsonPath("$.monthlySpaceFee").value(45000.00))
                .andExpect(jsonPath("$.feeDueDay").value(10))
                .andExpect(jsonPath("$.isActive").value(true))
                .andReturn();

        String merchantId = created.getResponse().getContentAsString()
                .split("\"merchantId\":\"")[1].split("\"")[0];

        // Reject duplicate skuPrefix in same store -> 409 Conflict
        String duplicatePayload = """
                {
                  "brandName": "Otro Emprendedor",
                  "skuPrefix": "%s",
                  "monthlySpaceFee": 30000.00,
                  "feeDueDay": 5
                }
                """.formatted(expectedPrefix.toLowerCase());

        mockMvc.perform(post("/api/v1/admin/merchants")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(duplicatePayload))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.errorCode").value("BUSINESS_CONFLICT"));

        // Edit and soft-deactivate
        String updatePayload = """
                {
                  "monthlySpaceFee": 52000.00,
                  "feeDueDay": 15,
                  "isActive": false
                }
                """;

        mockMvc.perform(patch("/api/v1/admin/merchants/" + merchantId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updatePayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.monthlySpaceFee").value(52000.00))
                .andExpect(jsonPath("$.feeDueDay").value(15))
                .andExpect(jsonPath("$.isActive").value(false));

        // Get by ID verifies persistence
        mockMvc.perform(get("/api/v1/admin/merchants/" + merchantId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.skuPrefix").value(expectedPrefix))
                .andExpect(jsonPath("$.isActive").value(false));
    }

    @Test
    void shouldCreateAutoSlugifyRejectDuplicateAndDeactivateCategory() throws Exception {
        String uniqueToken = UUID.randomUUID().toString().substring(0, 6).toLowerCase();
        String name = "Velas & Aromas Cerámica " + uniqueToken;
        String expectedSlug = "velas-aromas-ceramica-" + uniqueToken;

        String createPayload = """
                {
                  "name": "%s"
                }
                """.formatted(name);

        MvcResult created = mockMvc.perform(post("/api/v1/admin/categories")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value(name))
                .andExpect(jsonPath("$.slug").value(expectedSlug))
                .andExpect(jsonPath("$.isActive").value(true))
                .andReturn();

        String categoryId = created.getResponse().getContentAsString()
                .split("\"id\":\"")[1].split("\"")[0];

        // Duplicate slug in same store -> 409 Conflict
        mockMvc.perform(post("/api/v1/admin/categories")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createPayload))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.errorCode").value("BUSINESS_CONFLICT"));

        // Soft-deactivate category
        mockMvc.perform(delete("/api/v1/admin/categories/" + categoryId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isActive").value(false));
    }

    @Test
    void shouldPropagateRenamedCategoryToAdminAndPublicProducts() throws Exception {
        String token = UUID.randomUUID().toString().substring(0, 6).toLowerCase();
        String skuPrefix = "CAT" + token.substring(0, 4).toUpperCase();

        // Create active merchant
        String merchantPayload = """
                {
                  "brandName": "Taller Categoría %s",
                  "skuPrefix": "%s",
                  "monthlySpaceFee": 30000.00,
                  "feeDueDay": 10
                }
                """.formatted(token, skuPrefix);

        MvcResult merchantCreated = mockMvc.perform(post("/api/v1/admin/merchants")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(merchantPayload))
                .andExpect(status().isCreated())
                .andReturn();
        String merchantId = merchantCreated.getResponse().getContentAsString()
                .split("\"merchantId\":\"")[1].split("\"")[0];

        // Create category
        String initialName = "Cerámica Inicial " + token;
        MvcResult categoryCreated = mockMvc.perform(post("/api/v1/admin/categories")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + initialName + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String categoryId = categoryCreated.getResponse().getContentAsString()
                .split("\"id\":\"")[1].split("\"")[0];

        // Create active web-visible product linked by categoryId
        String productPayload = """
                {
                  "merchantId": "%s",
                  "categoryId": "%s",
                  "sku": "001",
                  "name": "Taza Artesanal %s",
                  "unitPrice": 12500.00,
                  "stockAvailable": 5,
                  "channelVisibility": "BOTH",
                  "isActive": true
                }
                """.formatted(merchantId, categoryId, token);

        mockMvc.perform(post("/api/v1/admin/products")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(productPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.categoryId").value(categoryId))
                .andExpect(jsonPath("$.categoryName").value(initialName));

        // Rename category (regenerates slug automatically)
        String renamedName = "Bazar & Cerámica " + token;
        String expectedNewSlug = "bazar-ceramica-" + token;

        mockMvc.perform(patch("/api/v1/admin/categories/" + categoryId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + renamedName + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value(renamedName))
                .andExpect(jsonPath("$.slug").value(expectedNewSlug));

        // Verify admin products list reflects new categoryName when filtering by categoryId
        mockMvc.perform(get("/api/v1/admin/products")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("categoryId", categoryId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].categoryId").value(categoryId))
                .andExpect(jsonPath("$.content[0].categoryName").value(renamedName));

        // Verify public catalog reflects new categoryName and categorySlug when filtering by new slug
        mockMvc.perform(get("/api/v1/public/catalog/products")
                        .param("categorySlug", expectedNewSlug))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].categoryName").value(renamedName))
                .andExpect(jsonPath("$.content[0].categorySlug").value(expectedNewSlug));
    }
}
