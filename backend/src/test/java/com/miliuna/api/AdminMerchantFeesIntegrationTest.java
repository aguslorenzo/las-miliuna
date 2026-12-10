package com.miliuna.api;

import com.miliuna.api.auth.domain.User;
import com.miliuna.api.auth.domain.UserRepository;
import com.miliuna.api.auth.service.JwtService;
import com.miliuna.api.ledger.domain.FeePaymentMethod;
import com.miliuna.api.ledger.domain.MerchantFeePayment;
import com.miliuna.api.ledger.domain.MerchantFeePaymentRepository;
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
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AdminMerchantFeesIntegrationTest extends AbstractIntegrationTest {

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
    private MerchantFeePaymentRepository feePaymentRepository;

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
    void shouldClampFebruaryEndOfMonthDueDayIncludeHistoricalInactiveMerchantAndComputeStatuses() throws Exception {
        Merchant paidMerchant = createStoreMerchant(defaultStore.getId(), "Feb Pagado", "25000.00", 31, true, "+54 9 2494-112233");
        Merchant overdueMerchant = createStoreMerchant(defaultStore.getId(), "Feb Vencido", "20000.00", 31, true, null);
        Merchant futurePendingMerchant = createStoreMerchant(defaultStore.getId(), "Futuro Pendiente", "15000.00", 15, true, "2494998877");
        Merchant zeroRentMerchant = createStoreMerchant(defaultStore.getId(), "Sin Alquiler", "0.00", 10, true, null);
        Merchant inactivePaidMerchant = createStoreMerchant(defaultStore.getId(), "Inactivo Historico", "30000.00", 10, false, null);

        // Pay February 2026 for paidMerchant and inactivePaidMerchant
        saveFeePayment(defaultStore.getId(), paidMerchant.getId(), "2026-02", "25000.00", FeePaymentMethod.TRANSFER_QR);
        saveFeePayment(defaultStore.getId(), inactivePaidMerchant.getId(), "2026-02", "28000.00", FeePaymentMethod.CASH);

        MvcResult febResult = mockMvc.perform(get("/api/v1/admin/fees")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("period", "2026-02"))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode febList = objectMapper.readTree(febResult.getResponse().getContentAsString());

        JsonNode paidNode = findByMerchantId(febList, paidMerchant.getId());
        assertThat(paidNode).isNotNull();
        assertThat(paidNode.get("contactPhone").asText()).isEqualTo("+54 9 2494-112233");
        assertThat(paidNode.get("dueDate").asText()).isEqualTo("2026-02-28");
        assertThat(paidNode.get("status").asText()).isEqualTo("PAID");
        assertThat(new BigDecimal(paidNode.get("paidAmount").asText())).isEqualByComparingTo("25000.00");

        JsonNode overdueNode = findByMerchantId(febList, overdueMerchant.getId());
        assertThat(overdueNode).isNotNull();
        assertThat(overdueNode.get("contactPhone").isNull()).isTrue();
        assertThat(overdueNode.get("dueDate").asText()).isEqualTo("2026-02-28");
        assertThat(overdueNode.get("status").asText()).isEqualTo("OVERDUE");

        JsonNode inactiveNode = findByMerchantId(febList, inactivePaidMerchant.getId());
        assertThat(inactiveNode).isNotNull();
        assertThat(inactiveNode.get("isActive").asBoolean()).isFalse();
        assertThat(inactiveNode.get("status").asText()).isEqualTo("PAID");
        assertThat(new BigDecimal(inactiveNode.get("paidAmount").asText())).isEqualByComparingTo("28000.00");

        assertThat(findByMerchantId(febList, zeroRentMerchant.getId())).isNull();

        // Future period (2099-06) should be PENDING for unpaid active merchants
        MvcResult futureResult = mockMvc.perform(get("/api/v1/admin/fees")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("period", "2099-06"))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode futureList = objectMapper.readTree(futureResult.getResponse().getContentAsString());
        JsonNode pendingNode = findByMerchantId(futureList, futurePendingMerchant.getId());
        assertThat(pendingNode).isNotNull();
        assertThat(pendingNode.get("status").asText()).isEqualTo("PENDING");
        assertThat(pendingNode.get("dueDate").asText()).isEqualTo("2099-06-15");
    }

    @Test
    void shouldRegisterIndependentFeePaymentWithoutTouchingLedgerAndRejectDuplicate409() throws Exception {
        Merchant merchant = createStoreMerchant(defaultStore.getId(), "Marca Cuota", "25000.00", 10, true, null);
        long ledgerCountBefore = ledgerRepository.findByStoreIdAndMerchantIdOrderByCreatedAtDesc(
                defaultStore.getId(),
                merchant.getId()
        ).size();

        String body = """
                {
                  "billingPeriod": "2026-12",
                  "amount": 25000.00,
                  "paymentMethod": "TRANSFER_QR",
                  "notes": "Transferencia comprobante #8841"
                }
                """;

        mockMvc.perform(post("/api/v1/admin/merchants/{merchantId}/fees/pay", merchant.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.billingPeriod").value("2026-12"))
                .andExpect(jsonPath("$.amount").value(25000.00))
                .andExpect(jsonPath("$.paymentMethod").value("TRANSFER_QR"))
                .andExpect(jsonPath("$.createdByUserId").value(adminUser.getId().toString()));

        // Ledger MUST remain completely untouched
        long ledgerCountAfter = ledgerRepository.findByStoreIdAndMerchantIdOrderByCreatedAtDesc(
                defaultStore.getId(),
                merchant.getId()
        ).size();
        assertThat(ledgerCountAfter).isEqualTo(ledgerCountBefore);

        // Duplicate payment for same period -> 409 Conflict
        mockMvc.perform(post("/api/v1/admin/merchants/{merchantId}/fees/pay", merchant.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict());
    }

    private Merchant createStoreMerchant(UUID storeId, String name, String monthlyRent, Integer dueDay, boolean active, String contactPhone) {
        String prefix = "F" + UUID.randomUUID().toString().substring(0, 4).toUpperCase();
        Merchant m = new Merchant();
        m.setDisplayName(name + " " + prefix);
        m.setContactPhone(contactPhone);
        m = merchantRepository.saveAndFlush(m);

        StoreMerchant sm = new StoreMerchant();
        sm.setStoreId(storeId);
        sm.setMerchantId(m.getId());
        sm.setSkuPrefix(prefix);
        sm.setCommissionPercentage(new BigDecimal("10.00"));
        sm.setMonthlyRentAmount(new BigDecimal(monthlyRent));
        sm.setFeeDueDay(dueDay);
        sm.setActive(active);
        storeMerchantRepository.saveAndFlush(sm);
        return m;
    }

    private void saveFeePayment(UUID storeId, UUID merchantId, String period, String amount, FeePaymentMethod method) {
        MerchantFeePayment payment = new MerchantFeePayment();
        payment.setStoreId(storeId);
        payment.setMerchantId(merchantId);
        payment.setBillingPeriod(period);
        payment.setAmount(new BigDecimal(amount));
        payment.setPaymentMethod(method);
        payment.setCreatedByUserId(adminUser.getId());
        feePaymentRepository.saveAndFlush(payment);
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
