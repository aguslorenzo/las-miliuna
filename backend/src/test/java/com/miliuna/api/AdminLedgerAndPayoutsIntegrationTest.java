package com.miliuna.api;

import com.miliuna.api.auth.domain.User;
import com.miliuna.api.auth.domain.UserRepository;
import com.miliuna.api.auth.service.JwtService;
import com.miliuna.api.common.time.ArgentinaTime;
import com.miliuna.api.ledger.domain.LedgerEntryType;
import com.miliuna.api.ledger.domain.MerchantLedgerEntry;
import com.miliuna.api.ledger.domain.MerchantLedgerEntryRepository;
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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AdminLedgerAndPayoutsIntegrationTest extends AbstractIntegrationTest {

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
    private MerchantLedgerEntryRepository ledgerRepository;

    @Autowired
    private JwtService jwtService;

    private MockMvc mockMvc;
    private Store defaultStore;
    private User adminUser;
    private String adminToken;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();
        this.defaultStore = storeRepository.findBySlug("las-mili-y-una").orElseThrow();
        this.adminUser = userRepository.findByEmailIgnoreCase("admin@lasmiliyuna.com").orElseThrow();
        this.adminToken = jwtService.generateToken(adminUser, defaultStore.getId());
    }

    @Test
    void shouldReturnConsolidatedBalancesIncludingActiveZeroAndInactiveWithPendingBalance() throws Exception {
        Merchant activeWithMovements = createStoreMerchant(defaultStore.getId(), "Activa Con Movs", true);
        Merchant activeZero = createStoreMerchant(defaultStore.getId(), "Activa En Cero", true);
        Merchant inactiveWithDebt = createStoreMerchant(defaultStore.getId(), "Inactiva Con Deuda", false);
        Merchant inactiveZero = createStoreMerchant(defaultStore.getId(), "Inactiva En Cero", false);

        YearMonth currentMonth = ArgentinaTime.currentYearMonthAr();
        Instant inCurrentMonth = ArgentinaTime.startOfDayAr(currentMonth.atDay(1)).plusSeconds(3600);
        Instant inPrevMonth = ArgentinaTime.startOfDayAr(currentMonth.minusMonths(1).atDay(15));
        Instant payoutInstant = inCurrentMonth.plusSeconds(7200);

        saveEntry(defaultStore.getId(), activeWithMovements.getId(), LedgerEntryType.SALE_CREDIT, "10000.00", "Venta mes anterior", inPrevMonth);
        saveEntry(defaultStore.getId(), activeWithMovements.getId(), LedgerEntryType.SALE_CREDIT, "15000.00", "Venta mes actual", inCurrentMonth);
        saveEntry(defaultStore.getId(), activeWithMovements.getId(), LedgerEntryType.SALE_REVERSAL, "-2000.00", "Anulación", inCurrentMonth.plusSeconds(600));
        saveEntry(defaultStore.getId(), activeWithMovements.getId(), LedgerEntryType.PAYOUT_DEBIT, "-5000.00", "Pago parcial", payoutInstant);

        saveEntry(defaultStore.getId(), inactiveWithDebt.getId(), LedgerEntryType.SALE_CREDIT, "8500.00", "Venta antes de baja", inPrevMonth);

        MvcResult result = mockMvc.perform(get("/api/v1/admin/ledger/balances")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        JsonNode activeMovsNode = findByMerchantId(root, activeWithMovements.getId());
        JsonNode activeZeroNode = findByMerchantId(root, activeZero.getId());
        JsonNode inactiveDebtNode = findByMerchantId(root, inactiveWithDebt.getId());
        JsonNode inactiveZeroNode = findByMerchantId(root, inactiveZero.getId());

        assertThat(activeMovsNode).isNotNull();
        assertThat(new BigDecimal(activeMovsNode.get("currentBalance").asText())).isEqualByComparingTo("18000.00");
        assertThat(new BigDecimal(activeMovsNode.get("currentMonthCredited").asText())).isEqualByComparingTo("15000.00");
        assertThat(new BigDecimal(activeMovsNode.get("totalPaidOut").asText())).isEqualByComparingTo("5000.00");
        assertThat(activeMovsNode.get("lastPayoutAt").asText()).isNotBlank();
        assertThat(activeMovsNode.get("isActive").asBoolean()).isTrue();

        assertThat(activeZeroNode).isNotNull();
        assertThat(new BigDecimal(activeZeroNode.get("currentBalance").asText())).isEqualByComparingTo("0.00");
        assertThat(activeZeroNode.get("lastPayoutAt").isNull()).isTrue();

        assertThat(inactiveDebtNode).isNotNull();
        assertThat(inactiveDebtNode.get("isActive").asBoolean()).isFalse();
        assertThat(new BigDecimal(inactiveDebtNode.get("currentBalance").asText())).isEqualByComparingTo("8500.00");

        assertThat(inactiveZeroNode).isNull();
    }

    @Test
    void shouldFilterPaginatedStatementInArTimezoneAndRejectCrossTenant() throws Exception {
        Merchant merchant = createStoreMerchant(defaultStore.getId(), "Marca Extracto", true);

        // 2026-12-01T01:30:00Z == 2026-11-30 22:30 AR
        Instant nov30NightAr = Instant.parse("2026-12-01T01:30:00Z");
        // 2026-12-01T15:00:00Z == 2026-12-01 12:00 AR
        Instant dec01NoonAr = Instant.parse("2026-12-01T15:00:00Z");

        saveEntry(defaultStore.getId(), merchant.getId(), LedgerEntryType.SALE_CREDIT, "7000.00", "Venta noche Nov 30 AR", nov30NightAr);
        saveEntry(defaultStore.getId(), merchant.getId(), LedgerEntryType.SALE_CREDIT, "12000.00", "Venta Dic 1 AR", dec01NoonAr);
        saveEntry(defaultStore.getId(), merchant.getId(), LedgerEntryType.PAYOUT_DEBIT, "-3000.00", "Pago Dic 1 AR", dec01NoonAr.plusSeconds(60));

        mockMvc.perform(get("/api/v1/admin/merchants/{merchantId}/ledger", merchant.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .param("entryType", "SALE_CREDIT")
                        .param("from", "2026-12-01")
                        .param("to", "2026-12-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentBalance").value(16000.00))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].description").value("Venta Dic 1 AR"));

        // Cross-tenant merchant in another store must return 404
        Store otherStore = new Store();
        otherStore.setName("Otra Tienda");
        otherStore.setSlug("otra-tienda-" + UUID.randomUUID().toString().substring(0, 6));
        otherStore = storeRepository.saveAndFlush(otherStore);
        Merchant otherMerchant = createStoreMerchant(otherStore.getId(), "Marca Otra Tienda", true);

        mockMvc.perform(get("/api/v1/admin/merchants/{merchantId}/ledger", otherMerchant.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldRegisterPayoutWithIdempotencyOverdraftProtectionAndManualAdjustments() throws Exception {
        Merchant merchant = createStoreMerchant(defaultStore.getId(), "Marca Payouts", true);
        saveEntry(defaultStore.getId(), merchant.getId(), LedgerEntryType.SALE_CREDIT, "18000.00", "Venta inicial", Instant.now());

        // 1. Payout success (201 Created)
        String payoutBody = """
                {
                  "amount": 10000.00,
                  "notes": "Transferencia alias marca.ok",
                  "idempotencyKey": "pay-001"
                }
                """;
        MvcResult firstPayout = mockMvc.perform(post("/api/v1/admin/merchants/{merchantId}/ledger/payouts", merchant.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payoutBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.entryType").value("PAYOUT_DEBIT"))
                .andExpect(jsonPath("$.amount").value(-10000.00))
                .andExpect(jsonPath("$.createdByUserId").value(adminUser.getId().toString()))
                .andReturn();

        String firstEntryId = objectMapper.readTree(firstPayout.getResponse().getContentAsString()).get("id").asText();

        // 2. Idempotent retry with same idempotencyKey returns same entry without duplicating
        mockMvc.perform(post("/api/v1/admin/merchants/{merchantId}/ledger/payouts", merchant.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payoutBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(firstEntryId));

        assertThat(ledgerRepository.sumBalanceByStoreIdAndMerchantId(defaultStore.getId(), merchant.getId()))
                .isEqualByComparingTo("8000.00");

        // 3. Overdraft attempt (20000 > 8000) -> 409 Conflict
        mockMvc.perform(post("/api/v1/admin/merchants/{merchantId}/ledger/payouts", merchant.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "amount": 20000.00,
                                  "notes": "Intento sobre-giro"
                                }
                                """))
                .andExpect(status().isConflict());

        // 4. Manual adjustment negative & positive
        mockMvc.perform(post("/api/v1/admin/merchants/{merchantId}/ledger/adjustments", merchant.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "amount": -1500.00,
                                  "reason": "Compensación por cambio de pieza",
                                  "idempotencyKey": "adj-001"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.entryType").value("MANUAL_ADJUSTMENT"))
                .andExpect(jsonPath("$.amount").value(-1500.00))
                .andExpect(jsonPath("$.createdByUserId").value(adminUser.getId().toString()));

        mockMvc.perform(post("/api/v1/admin/merchants/{merchantId}/ledger/adjustments", merchant.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "amount": 500.00,
                                  "reason": "Bonificación por promoción"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.amount").value(500.00));

        assertThat(ledgerRepository.sumBalanceByStoreIdAndMerchantId(defaultStore.getId(), merchant.getId()))
                .isEqualByComparingTo("7000.00");

        // 5. Validation errors: amount == 0 and blank reason -> 400
        mockMvc.perform(post("/api/v1/admin/merchants/{merchantId}/ledger/adjustments", merchant.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "amount": 0.00,
                                  "reason": "Cero inválido"
                                }
                                """))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/admin/merchants/{merchantId}/ledger/adjustments", merchant.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "amount": 100.00,
                                  "reason": "   "
                                }
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldExportLedgerCsvWithUtf8BomArDateFormattingAndSpanishLabels() throws Exception {
        Merchant merchant = createStoreMerchant(defaultStore.getId(), "Marca CSV", true);

        // 2026-12-01T01:30:00Z -> 30/11/2026 22:30 AR
        saveEntry(defaultStore.getId(), merchant.getId(), LedgerEntryType.SALE_CREDIT, "10000.00", "Venta fuera de filtro", Instant.parse("2026-12-01T01:30:00Z"));
        // 2026-12-02T14:15:00Z -> 02/12/2026 11:15 AR
        saveEntry(defaultStore.getId(), merchant.getId(), LedgerEntryType.SALE_CREDIT, "15000.00", "Venta Dic 2", Instant.parse("2026-12-02T14:15:00Z"));
        saveEntry(defaultStore.getId(), merchant.getId(), LedgerEntryType.SALE_REVERSAL, "-1500.00", "Anulación parcial", Instant.parse("2026-12-02T15:00:00Z"));
        saveEntry(defaultStore.getId(), merchant.getId(), LedgerEntryType.PAYOUT_DEBIT, "-5000.00", "Liquidación semanal", Instant.parse("2026-12-02T16:30:00Z"));
        saveEntry(defaultStore.getId(), merchant.getId(), LedgerEntryType.MANUAL_ADJUSTMENT, "250.00", "Ajuste de cortesía", Instant.parse("2026-12-02T17:45:00Z"));

        MvcResult result = mockMvc.perform(get("/api/v1/admin/merchants/{merchantId}/ledger/export", merchant.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .param("from", "2026-12-01")
                        .param("to", "2026-12-31"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "text/csv; charset=UTF-8"))
                .andReturn();

        byte[] bytes = result.getResponse().getContentAsByteArray();
        assertThat(bytes.length).isGreaterThan(3);
        assertThat(bytes[0]).isEqualTo((byte) 0xEF);
        assertThat(bytes[1]).isEqualTo((byte) 0xBB);
        assertThat(bytes[2]).isEqualTo((byte) 0xBF);

        String csvContent = new String(bytes, 3, bytes.length - 3, StandardCharsets.UTF_8);
        assertThat(csvContent).contains("Fecha,Tipo,Descripción,Monto");
        assertThat(csvContent).doesNotContain("Venta fuera de filtro");
        assertThat(csvContent).contains("02/12/2026 11:15,Venta,Venta Dic 2,15000.00");
        assertThat(csvContent).contains("02/12/2026 12:00,Anulación,Anulación parcial,-1500.00");
        assertThat(csvContent).contains("02/12/2026 13:30,Pago / Liquidación,Liquidación semanal,-5000.00");
        assertThat(csvContent).contains("02/12/2026 14:45,Ajuste manual,Ajuste de cortesía,250.00");
    }

    private Merchant createStoreMerchant(UUID storeId, String name, boolean active) {
        String prefix = "L" + UUID.randomUUID().toString().substring(0, 4).toUpperCase();
        Merchant m = new Merchant();
        m.setDisplayName(name + " " + prefix);
        m = merchantRepository.saveAndFlush(m);

        StoreMerchant sm = new StoreMerchant();
        sm.setStoreId(storeId);
        sm.setMerchantId(m.getId());
        sm.setSkuPrefix(prefix);
        sm.setCommissionPercentage(new BigDecimal("10.00"));
        sm.setActive(active);
        storeMerchantRepository.saveAndFlush(sm);
        return m;
    }

    private void saveEntry(
            UUID storeId,
            UUID merchantId,
            LedgerEntryType type,
            String amount,
            String description,
            Instant createdAt
    ) {
        MerchantLedgerEntry e = new MerchantLedgerEntry();
        e.setStoreId(storeId);
        e.setMerchantId(merchantId);
        e.setEntryType(type);
        e.setAmount(new BigDecimal(amount));
        e.setDescription(description);
        e.setCreatedAt(createdAt);
        ledgerRepository.saveAndFlush(e);
    }

    private JsonNode findByMerchantId(JsonNode arrayNode, UUID merchantId) {
        for (JsonNode item : arrayNode) {
            if (merchantId.toString().equals(item.get("merchantId").asText())) {
                return item;
            }
        }
        return null;
    }
}
