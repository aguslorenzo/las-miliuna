package com.miliuna.api;

import com.miliuna.api.auth.domain.User;
import com.miliuna.api.auth.domain.UserRepository;
import com.miliuna.api.auth.service.JwtService;
import com.miliuna.api.store.domain.ShippingZoneRepository;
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

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ShippingZoneAndEstimateIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private StoreRepository storeRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ShippingZoneRepository shippingZoneRepository;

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
        shippingZoneRepository.deleteAll(shippingZoneRepository.findByStoreIdOrderByPriorityDescNameAsc(defaultStore.getId()));
        User adminUser = userRepository.findByEmailIgnoreCase("admin@lasmiliyuna.com").orElseThrow();
        this.adminToken = jwtService.generateToken(adminUser, defaultStore.getId());
    }

    @Test
    void shouldManageAdminShippingZonesAndEstimatePublicShippingWithFallback() throws Exception {
        // 1. Before any zones exist -> fallback "Envío a coordinar con la tienda"
        mockMvc.perform(get("/api/v1/public/shipping/estimate")
                        .param("zipCode", "5000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.matched").value(false))
                .andExpect(jsonPath("$.zoneName").isEmpty())
                .andExpect(jsonPath("$.estimatedPrice").isEmpty())
                .andExpect(jsonPath("$.label").value("Envío a coordinar con la tienda"));

        // 2. Admin creates "Córdoba Capital" (5000-5099, 5105) priority 100
        String createCordoba = """
                {
                  "name": "Córdoba Capital",
                  "zipCodePatterns": "5000-5099, 5105",
                  "price": 4500.00,
                  "priority": 100
                }
                """;

        MvcResult cordobaRes = mockMvc.perform(post("/api/v1/admin/shipping-zones")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createCordoba))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Córdoba Capital"))
                .andExpect(jsonPath("$.zipCodePatterns").value("5000-5099, 5105"))
                .andExpect(jsonPath("$.price").value(4500.00))
                .andExpect(jsonPath("$.priority").value(100))
                .andExpect(jsonPath("$.isActive").value(true))
                .andReturn();

        String cordobaZoneId = cordobaRes.getResponse().getContentAsString()
                .split("\"id\":\"")[1].split("\"")[0];

        // 3. Admin creates "Interior Córdoba" (51*, 58*) priority 50
        String createInterior = """
                {
                  "name": "Interior Córdoba",
                  "zipCodePatterns": "51*, 58*",
                  "price": 6500.00,
                  "priority": 50
                }
                """;

        mockMvc.perform(post("/api/v1/admin/shipping-zones")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createInterior))
                .andExpect(status().isCreated());

        // 4. Reject invalid pattern syntax or negative price -> 400 Bad Request
        mockMvc.perform(post("/api/v1/admin/shipping-zones")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Zona Inválida",
                                  "zipCodePatterns": "9999-1000",
                                  "price": 1000.00
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));

        // 5. Public estimate matches Córdoba Capital for 5000 and 5105
        mockMvc.perform(get("/api/v1/public/shipping/estimate")
                        .param("zipCode", "X5000ABC"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.zipCode").value("5000"))
                .andExpect(jsonPath("$.matched").value(true))
                .andExpect(jsonPath("$.zoneName").value("Córdoba Capital"))
                .andExpect(jsonPath("$.estimatedPrice").value(4500.00));

        // 6. Public estimate matches Interior Córdoba for 5800 (Río Cuarto)
        mockMvc.perform(get("/api/v1/public/shipping/estimate")
                        .param("zipCode", "5800"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.matched").value(true))
                .andExpect(jsonPath("$.zoneName").value("Interior Córdoba"))
                .andExpect(jsonPath("$.estimatedPrice").value(6500.00));

        // 7. Unmatched zip 9410 (Ushuaia) returns fallback
        mockMvc.perform(get("/api/v1/public/shipping/estimate")
                        .param("zipCode", "9410"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.matched").value(false))
                .andExpect(jsonPath("$.label").value("Envío a coordinar con la tienda"));

        // 8. Update price and deactivate Córdoba Capital
        mockMvc.perform(patch("/api/v1/admin/shipping-zones/" + cordobaZoneId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "price": 4900.00
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.price").value(4900.00));

        mockMvc.perform(delete("/api/v1/admin/shipping-zones/" + cordobaZoneId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());

        // Now 5105 falls through to Interior Córdoba (51*)
        mockMvc.perform(get("/api/v1/public/shipping/estimate")
                        .param("zipCode", "5105"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.matched").value(true))
                .andExpect(jsonPath("$.zoneName").value("Interior Córdoba"));
    }
}
