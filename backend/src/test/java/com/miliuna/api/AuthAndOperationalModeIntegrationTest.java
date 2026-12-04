package com.miliuna.api;

import com.miliuna.api.auth.domain.User;
import com.miliuna.api.auth.domain.UserRepository;
import com.miliuna.api.auth.domain.UserRole;
import com.miliuna.api.auth.service.JwtService;
import com.miliuna.api.common.guard.RequireOnlineStoreOpen;
import com.miliuna.api.store.domain.OperationalMode;
import com.miliuna.api.store.domain.Store;
import com.miliuna.api.store.domain.StoreRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Import(AuthAndOperationalModeIntegrationTest.TestProtectedPublicControllerConfig.class)
class AuthAndOperationalModeIntegrationTest extends AbstractIntegrationTest {

    @TestConfiguration
    static class TestProtectedPublicControllerConfig {

        @RestController
        static class DummyPublicCheckoutProbeController {

            @PostMapping("/api/v1/public/test-checkout-probe")
            @RequireOnlineStoreOpen
            public ResponseEntity<Map<String, String>> probeCheckout() {
                return ResponseEntity.ok(Map.of("status", "CHECKOUT_ALLOWED"));
            }
        }
    }

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private StoreRepository storeRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private JwtDecoder jwtDecoder;

    private MockMvc mockMvc;
    private Store defaultStore;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();
        this.defaultStore = storeRepository.findBySlug("las-mili-y-una").orElseThrow();
        this.defaultStore.setOperationalMode(OperationalMode.ONLINE_OPEN);
        this.storeRepository.saveAndFlush(defaultStore);
    }

    @Test
    void loginWithValidAdminCredentialsReturnsJwtWithAllRequiredClaims() throws Exception {
        String loginPayload = """
                {
                  "email": "admin@lasmiliyuna.com",
                  "password": "AdminMili123!"
                }
                """;

        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(43200))
                .andExpect(jsonPath("$.email").value("admin@lasmiliyuna.com"))
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.storeId").value(defaultStore.getId().toString()))
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andReturn();

        String body = result.getResponse().getContentAsString();
        String token = body.split("\"accessToken\":\"")[1].split("\"")[0];

        Jwt decoded = jwtDecoder.decode(token);
        assertThat(decoded.getSubject()).isNotBlank();
        assertThat(decoded.getClaimAsString("email")).isEqualTo("admin@lasmiliyuna.com");
        assertThat(decoded.getClaimAsString("role")).isEqualTo("ADMIN");
        assertThat(decoded.getClaimAsString("store_id")).isEqualTo(defaultStore.getId().toString());
    }

    @Test
    void loginWithInvalidPasswordOrUnknownEmailReturns401ProblemDetailInSpanish() throws Exception {
        String wrongPasswordPayload = """
                {
                  "email": "admin@lasmiliyuna.com",
                  "password": "WrongPassword999!"
                }
                """;

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(wrongPasswordPayload))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.detail").value("Credenciales inválidas"))
                .andExpect(jsonPath("$.errorCode").value("INVALID_CREDENTIALS"));

        String unknownUserPayload = """
                {
                  "email": "noexiste@lasmiliyuna.com",
                  "password": "AdminMili123!"
                }
                """;

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(unknownUserPayload))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.detail").value("Credenciales inválidas"))
                .andExpect(jsonPath("$.errorCode").value("INVALID_CREDENTIALS"));
    }

    @Test
    void publicStoreStatusResolvesDefaultStoreAndRespectsXStoreSlugHeader() throws Exception {
        mockMvc.perform(get("/api/v1/public/store/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slug").value("las-mili-y-una"))
                .andExpect(jsonPath("$.operationalMode").value("ONLINE_OPEN"))
                .andExpect(jsonPath("$.onlineStoreOpen").value(true));

        mockMvc.perform(get("/api/v1/public/store/status")
                        .header("X-Store-Slug", "tienda-inexistente"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.errorCode").value("RESOURCE_NOT_FOUND"));
    }

    @Test
    void adminEndpointRequiresAdminRoleAndTogglesOperationalModeTriggering423LockedOnGuardedPublicEndpoint() throws Exception {
        String pausePayload = """
                {
                  "operationalMode": "POS_OPEN_WEB_PAUSED"
                }
                """;

        // 1. Unauthenticated -> 401
        mockMvc.perform(patch("/api/v1/admin/store/operational-mode")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(pausePayload))
                .andExpect(status().isUnauthorized());

        // 2. Merchant role -> 403
        User merchantUser = new User();
        merchantUser.setEmail("merchant-" + UUID.randomUUID() + "@test.com");
        merchantUser.setPasswordHash("hashed");
        merchantUser.setRole(UserRole.MERCHANT);
        merchantUser.setDefaultStoreId(defaultStore.getId());
        merchantUser = userRepository.saveAndFlush(merchantUser);
        String merchantToken = jwtService.generateToken(merchantUser, defaultStore.getId());

        mockMvc.perform(patch("/api/v1/admin/store/operational-mode")
                        .header("Authorization", "Bearer " + merchantToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(pausePayload))
                .andExpect(status().isForbidden());

        // 3. Guarded endpoint passes while ONLINE_OPEN
        mockMvc.perform(post("/api/v1/public/test-checkout-probe"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CHECKOUT_ALLOWED"));

        // 4. Admin toggles to POS_OPEN_WEB_PAUSED (even if an invalid X-Store-Slug header is sent, admin uses JWT store_id)
        User adminUser = userRepository.findByEmailIgnoreCase("admin@lasmiliyuna.com").orElseThrow();
        String adminToken = jwtService.generateToken(adminUser, defaultStore.getId());

        mockMvc.perform(patch("/api/v1/admin/store/operational-mode")
                        .header("Authorization", "Bearer " + adminToken)
                        .header("X-Store-Slug", "ignored-malicious-slug")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(pausePayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.operationalMode").value("POS_OPEN_WEB_PAUSED"))
                .andExpect(jsonPath("$.onlineStoreOpen").value(false));

        // 5. Public status reflects POS_OPEN_WEB_PAUSED
        mockMvc.perform(get("/api/v1/public/store/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.operationalMode").value("POS_OPEN_WEB_PAUSED"))
                .andExpect(jsonPath("$.onlineStoreOpen").value(false));

        // 6. Guarded endpoint now returns HTTP 423 Locked with Spanish ProblemDetail
        mockMvc.perform(post("/api/v1/public/test-checkout-probe"))
                .andExpect(status().isLocked())
                .andExpect(jsonPath("$.status").value(423))
                .andExpect(jsonPath("$.title").value("Tienda online pausada temporalmente"))
                .andExpect(jsonPath("$.errorCode").value("STORE_WEB_PAUSED"))
                .andExpect(jsonPath("$.timestamp").isNotEmpty());
    }

    @Test
    void authMeReturnsCurrentUserAndStoreContextOr401WhenUnauthenticatedOrDeactivated() throws Exception {
        // 1. Missing token -> 401
        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        // 2. Active user -> 200 OK with user and store operationalMode
        User adminUser = userRepository.findByEmailIgnoreCase("admin@lasmiliyuna.com").orElseThrow();
        String adminToken = jwtService.generateToken(adminUser, defaultStore.getId());

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(adminUser.getId().toString()))
                .andExpect(jsonPath("$.email").value("admin@lasmiliyuna.com"))
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.storeId").value(defaultStore.getId().toString()))
                .andExpect(jsonPath("$.storeName").value(defaultStore.getName()))
                .andExpect(jsonPath("$.storeSlug").value(defaultStore.getSlug()))
                .andExpect(jsonPath("$.operationalMode").value("ONLINE_OPEN"));

        // 3. Deactivated user -> 401 Unauthorized ProblemDetail in Spanish
        User tempUser = new User();
        tempUser.setEmail("temp-" + UUID.randomUUID() + "@lasmiliyuna.com");
        tempUser.setPasswordHash("hashed");
        tempUser.setRole(UserRole.MERCHANT);
        tempUser.setDefaultStoreId(defaultStore.getId());
        tempUser.setActive(true);
        tempUser = userRepository.saveAndFlush(tempUser);

        String tempUserToken = jwtService.generateToken(tempUser, defaultStore.getId());

        tempUser.setActive(false);
        userRepository.saveAndFlush(tempUser);

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + tempUserToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.title").value("No autorizado"));
    }
}
