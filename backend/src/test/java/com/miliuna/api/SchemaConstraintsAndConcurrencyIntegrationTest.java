package com.miliuna.api;

import com.miliuna.api.catalog.domain.Product;
import com.miliuna.api.catalog.domain.ProductRepository;
import com.miliuna.api.ledger.domain.LedgerEntryType;
import com.miliuna.api.ledger.domain.MerchantLedgerEntry;
import com.miliuna.api.ledger.domain.MerchantLedgerEntryRepository;
import com.miliuna.api.merchant.domain.Merchant;
import com.miliuna.api.merchant.domain.MerchantRepository;
import com.miliuna.api.merchant.domain.StoreMerchant;
import com.miliuna.api.merchant.domain.StoreMerchantRepository;
import com.miliuna.api.order.domain.FulfillmentType;
import com.miliuna.api.order.domain.Order;
import com.miliuna.api.order.domain.OrderChannel;
import com.miliuna.api.order.domain.OrderRepository;
import com.miliuna.api.order.domain.OrderStatus;
import com.miliuna.api.store.domain.Store;
import com.miliuna.api.store.domain.StoreRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SchemaConstraintsAndConcurrencyIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private StoreRepository storeRepository;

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
    private JdbcTemplate jdbcTemplate;

    private Store defaultStore;
    private Merchant testMerchant;

    @BeforeEach
    void setUp() {
        defaultStore = storeRepository.findBySlug("las-mili-y-una").orElseThrow();
        Merchant m = new Merchant();
        m.setDisplayName("Emprendedor Test " + UUID.randomUUID());
        testMerchant = merchantRepository.saveAndFlush(m);
    }

    @Test
    void shouldRejectNegativeStockOrNegativePriceInProducts() {
        Product negativeStockProduct = new Product();
        negativeStockProduct.setStoreId(defaultStore.getId());
        negativeStockProduct.setMerchantId(testMerchant.getId());
        negativeStockProduct.setSku("SKU-NEG-STOCK-" + UUID.randomUUID());
        negativeStockProduct.setName("Producto Stock Negativo");
        negativeStockProduct.setUnitPrice(new BigDecimal("1500.00"));
        negativeStockProduct.setStockAvailable(-1);

        assertThatThrownBy(() -> productRepository.saveAndFlush(negativeStockProduct))
                .isInstanceOf(DataIntegrityViolationException.class);

        Product negativePriceProduct = new Product();
        negativePriceProduct.setStoreId(defaultStore.getId());
        negativePriceProduct.setMerchantId(testMerchant.getId());
        negativePriceProduct.setSku("SKU-NEG-PRICE-" + UUID.randomUUID());
        negativePriceProduct.setName("Producto Precio Negativo");
        negativePriceProduct.setUnitPrice(new BigDecimal("-10.00"));
        negativePriceProduct.setStockAvailable(5);

        assertThatThrownBy(() -> productRepository.saveAndFlush(negativePriceProduct))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void shouldRejectZeroAmountInMerchantLedgerEntries() {
        MerchantLedgerEntry zeroEntry = new MerchantLedgerEntry();
        zeroEntry.setStoreId(defaultStore.getId());
        zeroEntry.setMerchantId(testMerchant.getId());
        zeroEntry.setEntryType(LedgerEntryType.MANUAL_ADJUSTMENT);
        zeroEntry.setAmount(BigDecimal.ZERO);
        zeroEntry.setDescription("Asiento inválido con monto cero");

        assertThatThrownBy(() -> ledgerRepository.saveAndFlush(zeroEntry))
                .isInstanceOf(DataIntegrityViolationException.class);

        MerchantLedgerEntry creditEntry = new MerchantLedgerEntry();
        creditEntry.setStoreId(defaultStore.getId());
        creditEntry.setMerchantId(testMerchant.getId());
        creditEntry.setEntryType(LedgerEntryType.SALE_CREDIT);
        creditEntry.setAmount(new BigDecimal("2500.00"));
        creditEntry.setDescription("Crédito por venta");
        assertThat(ledgerRepository.saveAndFlush(creditEntry).getId()).isNotNull();

        MerchantLedgerEntry debitEntry = new MerchantLedgerEntry();
        debitEntry.setStoreId(defaultStore.getId());
        debitEntry.setMerchantId(testMerchant.getId());
        debitEntry.setEntryType(LedgerEntryType.PAYOUT_DEBIT);
        debitEntry.setAmount(new BigDecimal("-2500.00"));
        debitEntry.setDescription("Débito por liquidación");
        assertThat(ledgerRepository.saveAndFlush(debitEntry).getId()).isNotNull();
    }

    @Test
    void shouldEnforceOptimisticLockingOnProductConcurrentUpdate() {
        Product created = new Product();
        created.setStoreId(defaultStore.getId());
        created.setMerchantId(testMerchant.getId());
        created.setSku("SKU-LOCK-" + UUID.randomUUID());
        created.setName("Producto Concurrencia");
        created.setUnitPrice(new BigDecimal("5000.00"));
        created.setInitialQuantity(1);
        created.setStockAvailable(1);
        Product saved = productRepository.saveAndFlush(created);

        Product tx1Product = productRepository.findById(saved.getId()).orElseThrow();
        Product tx2Product = productRepository.findById(saved.getId()).orElseThrow();

        tx1Product.setStockAvailable(0);
        productRepository.saveAndFlush(tx1Product);

        tx2Product.setStockAvailable(0);
        assertThatThrownBy(() -> productRepository.saveAndFlush(tx2Product))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);
    }

    @Test
    void shouldAllowSameOrderNumberAcrossDifferentStoresButRejectDuplicateInSameStore() {
        Store secondStore = new Store();
        secondStore.setName("Segunda Tienda");
        secondStore.setSlug("segunda-tienda-" + UUID.randomUUID());
        secondStore = storeRepository.saveAndFlush(secondStore);

        String sharedOrderNumber = "ORD-2026-0001";

        Order orderStore1 = buildOrder(defaultStore.getId(), sharedOrderNumber);
        orderRepository.saveAndFlush(orderStore1);

        Order orderStore2 = buildOrder(secondStore.getId(), sharedOrderNumber);
        assertThat(orderRepository.saveAndFlush(orderStore2).getId()).isNotNull();

        Order duplicateOrderStore1 = buildOrder(defaultStore.getId(), sharedOrderNumber);
        assertThatThrownBy(() -> orderRepository.saveAndFlush(duplicateOrderStore1))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void shouldEnforceV2StoreMerchantSkuPrefixUniquenessAndCheckConstraints() {
        String prefix = "T3" + UUID.randomUUID().toString().substring(0, 4).toUpperCase();

        StoreMerchant sm1 = new StoreMerchant();
        sm1.setStoreId(defaultStore.getId());
        sm1.setMerchantId(testMerchant.getId());
        sm1.setSkuPrefix(prefix);
        sm1.setFeeDueDay(10);
        storeMerchantRepository.saveAndFlush(sm1);

        Merchant secondMerchant = new Merchant();
        secondMerchant.setDisplayName("Emprendedor 2 " + UUID.randomUUID());
        secondMerchant = merchantRepository.saveAndFlush(secondMerchant);

        StoreMerchant duplicatePrefixSameStore = new StoreMerchant();
        duplicatePrefixSameStore.setStoreId(defaultStore.getId());
        duplicatePrefixSameStore.setMerchantId(secondMerchant.getId());
        duplicatePrefixSameStore.setSkuPrefix(prefix);
        duplicatePrefixSameStore.setFeeDueDay(15);

        assertThatThrownBy(() -> storeMerchantRepository.saveAndFlush(duplicatePrefixSameStore))
                .isInstanceOf(DataIntegrityViolationException.class);

        Merchant thirdMerchant = new Merchant();
        thirdMerchant.setDisplayName("Emprendedor 3 " + UUID.randomUUID());
        thirdMerchant = merchantRepository.saveAndFlush(thirdMerchant);

        StoreMerchant invalidFeeDueDay = new StoreMerchant();
        invalidFeeDueDay.setStoreId(defaultStore.getId());
        invalidFeeDueDay.setMerchantId(thirdMerchant.getId());
        invalidFeeDueDay.setSkuPrefix("V2-" + UUID.randomUUID().toString().substring(0, 4).toUpperCase());
        invalidFeeDueDay.setFeeDueDay(32);

        assertThatThrownBy(() -> storeMerchantRepository.saveAndFlush(invalidFeeDueDay))
                .isInstanceOf(DataIntegrityViolationException.class);

        Product negativeThresholdProduct = new Product();
        negativeThresholdProduct.setStoreId(defaultStore.getId());
        negativeThresholdProduct.setMerchantId(testMerchant.getId());
        negativeThresholdProduct.setSku("SKU-NEG-THRESH-" + UUID.randomUUID());
        negativeThresholdProduct.setName("Producto Umbral Negativo");
        negativeThresholdProduct.setUnitPrice(new BigDecimal("1500.00"));
        negativeThresholdProduct.setStockAvailable(2);
        negativeThresholdProduct.setLowStockThreshold(-1);

        assertThatThrownBy(() -> productRepository.saveAndFlush(negativeThresholdProduct))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void shouldEnforceV3MpPaymentIdUniquenessPerStoreAndLedgerSaleCreditPartialUniqueIndex() {
        assertThat(defaultStore.getWhatsappPhone()).isNotBlank();

        String sharedMpPaymentId = "MP-PAY-" + UUID.randomUUID();

        Order order1 = buildOrder(defaultStore.getId(), "ORD-V3-1-" + UUID.randomUUID());
        order1.setMpPaymentId(sharedMpPaymentId);
        order1.setPublicAccessToken("tok-" + UUID.randomUUID());
        order1 = orderRepository.saveAndFlush(order1);

        Order order2SameStoreDuplicateMp = buildOrder(defaultStore.getId(), "ORD-V3-2-" + UUID.randomUUID());
        order2SameStoreDuplicateMp.setMpPaymentId(sharedMpPaymentId);
        order2SameStoreDuplicateMp.setPublicAccessToken("tok-" + UUID.randomUUID());

        assertThatThrownBy(() -> orderRepository.saveAndFlush(order2SameStoreDuplicateMp))
                .isInstanceOf(DataIntegrityViolationException.class);

        MerchantLedgerEntry saleCredit1 = new MerchantLedgerEntry();
        saleCredit1.setStoreId(defaultStore.getId());
        saleCredit1.setMerchantId(testMerchant.getId());
        saleCredit1.setOrderId(order1.getId());
        saleCredit1.setEntryType(LedgerEntryType.SALE_CREDIT);
        saleCredit1.setAmount(new BigDecimal("900.00"));
        saleCredit1.setDescription("Venta orden 1");
        ledgerRepository.saveAndFlush(saleCredit1);

        MerchantLedgerEntry duplicateSaleCreditSameOrderAndMerchant = new MerchantLedgerEntry();
        duplicateSaleCreditSameOrderAndMerchant.setStoreId(defaultStore.getId());
        duplicateSaleCreditSameOrderAndMerchant.setMerchantId(testMerchant.getId());
        duplicateSaleCreditSameOrderAndMerchant.setOrderId(order1.getId());
        duplicateSaleCreditSameOrderAndMerchant.setEntryType(LedgerEntryType.SALE_CREDIT);
        duplicateSaleCreditSameOrderAndMerchant.setAmount(new BigDecimal("900.00"));
        duplicateSaleCreditSameOrderAndMerchant.setDescription("Duplicado de venta orden 1");

        assertThatThrownBy(() -> ledgerRepository.saveAndFlush(duplicateSaleCreditSameOrderAndMerchant))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void shouldEnforceV4SaleReversalUniqueIndexAndOrderChannelIndex() {
        Integer indexCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM pg_indexes WHERE schemaname = 'public' AND tablename = 'orders' AND indexname = 'idx_orders_store_channel_created'",
                Integer.class
        );
        assertThat(indexCount).isEqualTo(1);

        Order order = buildOrder(defaultStore.getId(), "ORD-V4-1-" + UUID.randomUUID());
        order = orderRepository.saveAndFlush(order);

        MerchantLedgerEntry saleCredit = new MerchantLedgerEntry();
        saleCredit.setStoreId(defaultStore.getId());
        saleCredit.setMerchantId(testMerchant.getId());
        saleCredit.setOrderId(order.getId());
        saleCredit.setEntryType(LedgerEntryType.SALE_CREDIT);
        saleCredit.setAmount(new BigDecimal("900.00"));
        saleCredit.setDescription("Venta orden V4");
        ledgerRepository.saveAndFlush(saleCredit);

        MerchantLedgerEntry saleReversal1 = new MerchantLedgerEntry();
        saleReversal1.setStoreId(defaultStore.getId());
        saleReversal1.setMerchantId(testMerchant.getId());
        saleReversal1.setOrderId(order.getId());
        saleReversal1.setEntryType(LedgerEntryType.SALE_REVERSAL);
        saleReversal1.setAmount(new BigDecimal("-900.00"));
        saleReversal1.setDescription("Reversa orden V4");
        assertThat(ledgerRepository.saveAndFlush(saleReversal1).getId()).isNotNull();

        MerchantLedgerEntry duplicateSaleReversal = new MerchantLedgerEntry();
        duplicateSaleReversal.setStoreId(defaultStore.getId());
        duplicateSaleReversal.setMerchantId(testMerchant.getId());
        duplicateSaleReversal.setOrderId(order.getId());
        duplicateSaleReversal.setEntryType(LedgerEntryType.SALE_REVERSAL);
        duplicateSaleReversal.setAmount(new BigDecimal("-900.00"));
        duplicateSaleReversal.setDescription("Duplicado reversa orden V4");

        assertThatThrownBy(() -> ledgerRepository.saveAndFlush(duplicateSaleReversal))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private Order buildOrder(UUID storeId, String orderNumber) {
        Order order = new Order();
        order.setStoreId(storeId);
        order.setOrderNumber(orderNumber);
        order.setChannel(OrderChannel.IN_STORE);
        order.setStatus(OrderStatus.PAID);
        order.setFulfillmentType(FulfillmentType.STORE_PICKUP);
        order.setSubtotalAmount(new BigDecimal("1000.00"));
        order.setTotalAmount(new BigDecimal("1000.00"));
        return order;
    }
}
