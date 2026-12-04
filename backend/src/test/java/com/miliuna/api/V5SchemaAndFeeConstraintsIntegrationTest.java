package com.miliuna.api;

import com.miliuna.api.ledger.domain.FeePaymentMethod;
import com.miliuna.api.ledger.domain.LedgerEntryType;
import com.miliuna.api.ledger.domain.MerchantFeePayment;
import com.miliuna.api.ledger.domain.MerchantFeePaymentRepository;
import com.miliuna.api.ledger.domain.MerchantLedgerEntry;
import com.miliuna.api.ledger.domain.MerchantLedgerEntryRepository;
import com.miliuna.api.merchant.domain.Merchant;
import com.miliuna.api.merchant.domain.MerchantRepository;
import com.miliuna.api.store.domain.Store;
import com.miliuna.api.store.domain.StoreRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class V5SchemaAndFeeConstraintsIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private StoreRepository storeRepository;

    @Autowired
    private MerchantRepository merchantRepository;

    @Autowired
    private MerchantLedgerEntryRepository ledgerRepository;

    @Autowired
    private MerchantFeePaymentRepository feePaymentRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Store defaultStore;
    private Merchant testMerchant;

    @BeforeEach
    void setUp() {
        defaultStore = storeRepository.findBySlug("las-mili-y-una").orElseThrow();
        Merchant m = new Merchant();
        m.setDisplayName("Emprendedor V5 " + UUID.randomUUID());
        testMerchant = merchantRepository.saveAndFlush(m);
    }

    @Test
    void shouldCreateAllV5IndexesInPgIndexes() {
        List<String> indexes = jdbcTemplate.queryForList(
                "SELECT indexname FROM pg_indexes WHERE schemaname = 'public'",
                String.class
        );

        assertThat(indexes).contains(
                "uq_ledger_store_merchant_idempotency",
                "uq_merchant_fee_payments_store_merchant_period",
                "idx_orders_store_paid_at",
                "idx_merchant_fee_payments_store_period",
                "idx_merchant_fee_payments_store_paid_at"
        );
    }

    @Test
    void shouldEnforceUniqueLedgerIdempotencyKeyPerStoreAndMerchant() {
        MerchantLedgerEntry first = new MerchantLedgerEntry();
        first.setStoreId(defaultStore.getId());
        first.setMerchantId(testMerchant.getId());
        first.setEntryType(LedgerEntryType.PAYOUT_DEBIT);
        first.setAmount(new BigDecimal("-1000.00"));
        first.setDescription("Liquidación 1");
        first.setIdempotencyKey("idem-key-001");
        ledgerRepository.saveAndFlush(first);

        MerchantLedgerEntry duplicate = new MerchantLedgerEntry();
        duplicate.setStoreId(defaultStore.getId());
        duplicate.setMerchantId(testMerchant.getId());
        duplicate.setEntryType(LedgerEntryType.PAYOUT_DEBIT);
        duplicate.setAmount(new BigDecimal("-1000.00"));
        duplicate.setDescription("Liquidación duplicada");
        duplicate.setIdempotencyKey("idem-key-001");

        assertThatThrownBy(() -> ledgerRepository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class);

        // Null idempotency keys should still be allowed multiple times
        MerchantLedgerEntry nullKey1 = new MerchantLedgerEntry();
        nullKey1.setStoreId(defaultStore.getId());
        nullKey1.setMerchantId(testMerchant.getId());
        nullKey1.setEntryType(LedgerEntryType.MANUAL_ADJUSTMENT);
        nullKey1.setAmount(new BigDecimal("500.00"));
        nullKey1.setDescription("Ajuste sin key 1");
        ledgerRepository.saveAndFlush(nullKey1);

        MerchantLedgerEntry nullKey2 = new MerchantLedgerEntry();
        nullKey2.setStoreId(defaultStore.getId());
        nullKey2.setMerchantId(testMerchant.getId());
        nullKey2.setEntryType(LedgerEntryType.MANUAL_ADJUSTMENT);
        nullKey2.setAmount(new BigDecimal("300.00"));
        nullKey2.setDescription("Ajuste sin key 2");
        assertThat(ledgerRepository.saveAndFlush(nullKey2).getId()).isNotNull();
    }

    @Test
    void shouldEnforceUniqueFeePaymentPerStoreMerchantAndPeriod() {
        MerchantFeePayment first = new MerchantFeePayment();
        first.setStoreId(defaultStore.getId());
        first.setMerchantId(testMerchant.getId());
        first.setBillingPeriod("2026-12");
        first.setAmount(new BigDecimal("25000.00"));
        first.setPaymentMethod(FeePaymentMethod.TRANSFER_QR);
        first.setNotes("Cuota diciembre");
        feePaymentRepository.saveAndFlush(first);

        MerchantFeePayment duplicate = new MerchantFeePayment();
        duplicate.setStoreId(defaultStore.getId());
        duplicate.setMerchantId(testMerchant.getId());
        duplicate.setBillingPeriod("2026-12");
        duplicate.setAmount(new BigDecimal("25000.00"));
        duplicate.setPaymentMethod(FeePaymentMethod.CASH);

        assertThatThrownBy(() -> feePaymentRepository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
