package com.miliuna.api;

import com.miliuna.api.catalog.domain.ChannelVisibility;
import com.miliuna.api.catalog.domain.Product;
import com.miliuna.api.catalog.domain.ProductRepository;
import com.miliuna.api.common.exception.PaymentGatewayException;
import com.miliuna.api.merchant.domain.Merchant;
import com.miliuna.api.merchant.domain.MerchantRepository;
import com.miliuna.api.merchant.domain.StoreMerchant;
import com.miliuna.api.merchant.domain.StoreMerchantRepository;
import com.miliuna.api.order.domain.Order;
import com.miliuna.api.order.domain.OrderItem;
import com.miliuna.api.order.domain.OrderItemRepository;
import com.miliuna.api.order.domain.OrderRepository;
import com.miliuna.api.order.domain.OrderStatus;
import com.miliuna.api.order.gateway.PaymentGatewayPort;
import com.miliuna.api.order.gateway.PreferenceResult;
import com.miliuna.api.store.domain.OperationalMode;
import com.miliuna.api.store.domain.ShippingZone;
import com.miliuna.api.store.domain.ShippingZoneRepository;
import com.miliuna.api.store.domain.Store;
import com.miliuna.api.store.domain.StoreRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class EcommerceCheckoutIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private StoreRepository storeRepository;

    @Autowired
    private MerchantRepository merchantRepository;

    @Autowired
    private StoreMerchantRepository storeMerchantRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private ShippingZoneRepository shippingZoneRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private OrderItemRepository orderItemRepository;

    @MockitoBean
    private PaymentGatewayPort paymentGatewayPort;

    private MockMvc mockMvc;
    private Store defaultStore;
    private Merchant merchant;

    @BeforeEach
    void setUp() {
        reset(paymentGatewayPort);
        this.mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();
        this.defaultStore = storeRepository.findBySlug("las-mili-y-una").orElseThrow();
        this.defaultStore.setOperationalMode(OperationalMode.ONLINE_OPEN);
        this.defaultStore = storeRepository.saveAndFlush(this.defaultStore);

        Merchant m = new Merchant();
        m.setDisplayName("Cerámica Checkout " + UUID.randomUUID());
        this.merchant = merchantRepository.saveAndFlush(m);

        StoreMerchant sm = new StoreMerchant();
        sm.setStoreId(defaultStore.getId());
        sm.setMerchantId(merchant.getId());
        sm.setSkuPrefix("CHK" + UUID.randomUUID().toString().substring(0, 4).toUpperCase());
        sm.setCommissionPercentage(new BigDecimal("10.00"));
        storeMerchantRepository.saveAndFlush(sm);
    }

    @AfterEach
    void tearDown() {
        Store store = storeRepository.findBySlug("las-mili-y-una").orElseThrow();
        if (store.getOperationalMode() != OperationalMode.ONLINE_OPEN) {
            store.setOperationalMode(OperationalMode.ONLINE_OPEN);
            storeRepository.saveAndFlush(store);
        }
    }

    @Test
    void shouldRejectCheckoutWith423LockedWhenStoreIsPausedForPhysicalPos() throws Exception {
        defaultStore.setOperationalMode(OperationalMode.POS_OPEN_WEB_PAUSED);
        storeRepository.saveAndFlush(defaultStore);

        Product product = createWebProduct(1, new BigDecimal("15000.00"));

        String payload = """
                {
                  "items": [{"productId": "%s", "quantity": 1}],
                  "fulfillmentType": "STORE_PICKUP",
                  "customerName": "Lucía Gómez",
                  "customerPhone": "3511112233"
                }
                """.formatted(product.getId());

        mockMvc.perform(post("/api/v1/public/checkout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isLocked())
                .andExpect(jsonPath("$.status").value(423))
                .andExpect(jsonPath("$.errorCode").value("STORE_WEB_PAUSED"));

        Product unchanged = productRepository.findById(product.getId()).orElseThrow();
        assertThat(unchanged.getStockAvailable()).isEqualTo(1);
        assertThat(unchanged.getStockReserved()).isEqualTo(0);
    }

    @Test
    void shouldReserveStockEnforceInformativeShippingAccountingRuleAndAttachPreferenceId() throws Exception {
        ShippingZone zone = new ShippingZone();
        zone.setStoreId(defaultStore.getId());
        zone.setName("Córdoba Capital");
        zone.setZipCodePatterns("5000-5099");
        zone.setPrice(new BigDecimal("4500.00"));
        zone.setPriority(100);
        zone.setActive(true);
        shippingZoneRepository.saveAndFlush(zone);

        Product product = createWebProduct(2, new BigDecimal("12000.00"));

        when(paymentGatewayPort.createPreference(any()))
                .thenReturn(new PreferenceResult("pref-mp-12345", "https://www.mercadopago.com.ar/checkout/v1/redirect?pref_id=pref-mp-12345"));

        String payload = """
                {
                  "items": [{"productId": "%s", "quantity": 2}],
                  "fulfillmentType": "SHIPPING",
                  "customerName": "Ana Pérez",
                  "customerPhone": "3515551234",
                  "customerEmail": "ana@example.com",
                  "shippingAddress": {
                    "street": "Av. Colón 1234",
                    "city": "Córdoba",
                    "province": "Córdoba",
                    "zipCode": "5000"
                  }
                }
                """.formatted(product.getId());

        MvcResult result = mockMvc.perform(post("/api/v1/public/checkout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.preferenceId").value("pref-mp-12345"))
                .andExpect(jsonPath("$.checkoutUrl").value("https://www.mercadopago.com.ar/checkout/v1/redirect?pref_id=pref-mp-12345"))
                .andExpect(jsonPath("$.publicAccessToken").isNotEmpty())
                .andExpect(jsonPath("$.subtotalAmount").value(24000.00))
                .andExpect(jsonPath("$.totalAmount").value(24000.00))
                .andExpect(jsonPath("$.shippingEstimateAmount").value(4500.00))
                .andReturn();

        String orderIdStr = result.getResponse().getContentAsString()
                .split("\"orderId\":\"")[1].split("\"")[0];
        UUID orderId = UUID.fromString(orderIdStr);

        Product updatedProduct = productRepository.findById(product.getId()).orElseThrow();
        assertThat(updatedProduct.getStockAvailable()).isEqualTo(0);
        assertThat(updatedProduct.getStockReserved()).isEqualTo(2);

        Order savedOrder = orderRepository.findById(orderId).orElseThrow();
        assertThat(savedOrder.getMpPreferenceId()).isEqualTo("pref-mp-12345");
        assertThat(savedOrder.getSubtotalAmount()).isEqualByComparingTo("24000.00");
        assertThat(savedOrder.getTotalAmount()).isEqualByComparingTo("24000.00");
        assertThat(savedOrder.getShippingAmount()).isEqualByComparingTo("4500.00");
        assertThat(savedOrder.getPublicAccessToken()).hasSizeGreaterThanOrEqualTo(32);

        List<OrderItem> savedItems = orderItemRepository.findByOrderIdOrderByCreatedAtAsc(orderId);
        assertThat(savedItems).hasSize(1);
        OrderItem item = savedItems.getFirst();
        assertThat(item.getCommissionPercentageSnapshot()).isEqualByComparingTo("10.00");
        assertThat(item.getStoreCommissionAmount()).isEqualByComparingTo("2400.00");
        assertThat(item.getMerchantEarningAmount()).isEqualByComparingTo("21600.00");
    }

    @Test
    void shouldAllowOnlyOneWinnerUnderRealConcurrencyForLastUnitInStock() throws Exception {
        Product uniqueArtisanPiece = createWebProduct(1, new BigDecimal("18000.00"));

        when(paymentGatewayPort.createPreference(any()))
                .thenReturn(new PreferenceResult("pref-concurrent", "https://mp.test/checkout"));

        String payload = """
                {
                  "items": [{"productId": "%s", "quantity": 1}],
                  "fulfillmentType": "STORE_PICKUP",
                  "customerName": "Comprador Concurrente",
                  "customerPhone": "3519998877"
                }
                """.formatted(uniqueArtisanPiece.getId());

        CountDownLatch readyLatch = new CountDownLatch(2);
        CountDownLatch startLatch = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<Integer> call1 = executor.submit(() -> {
                readyLatch.countDown();
                startLatch.await(5, TimeUnit.SECONDS);
                return mockMvc.perform(post("/api/v1/public/checkout")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(payload))
                        .andReturn().getResponse().getStatus();
            });

            Future<Integer> call2 = executor.submit(() -> {
                readyLatch.countDown();
                startLatch.await(5, TimeUnit.SECONDS);
                return mockMvc.perform(post("/api/v1/public/checkout")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(payload))
                        .andReturn().getResponse().getStatus();
            });

            assertThat(readyLatch.await(5, TimeUnit.SECONDS)).isTrue();
            startLatch.countDown();

            int status1 = call1.get(15, TimeUnit.SECONDS);
            int status2 = call2.get(15, TimeUnit.SECONDS);

            assertThat(List.of(status1, status2)).containsExactlyInAnyOrder(201, 409);

            Product afterRace = productRepository.findById(uniqueArtisanPiece.getId()).orElseThrow();
            assertThat(afterRace.getStockAvailable()).isEqualTo(0);
            assertThat(afterRace.getStockReserved()).isEqualTo(1);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldCompensateImmediatelyAndReleaseReservedStockWhenMercadoPagoFails() throws Exception {
        Product product = createWebProduct(1, new BigDecimal("9500.00"));

        when(paymentGatewayPort.createPreference(any()))
                .thenThrow(new PaymentGatewayException("Timeout simulado en MercadoPago"));

        String payload = """
                {
                  "items": [{"productId": "%s", "quantity": 1}],
                  "fulfillmentType": "STORE_PICKUP",
                  "customerName": "Cliente Fallo MP",
                  "customerPhone": "3514445566"
                }
                """.formatted(product.getId());

        mockMvc.perform(post("/api/v1/public/checkout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.status").value(502))
                .andExpect(jsonPath("$.errorCode").value("PAYMENT_GATEWAY_ERROR"));

        Product compensatedProduct = productRepository.findById(product.getId()).orElseThrow();
        assertThat(compensatedProduct.getStockAvailable()).isEqualTo(1);
        assertThat(compensatedProduct.getStockReserved()).isEqualTo(0);

        List<Order> cancelledOrders = orderRepository.findAll().stream()
                .filter(o -> "Cliente Fallo MP".equals(o.getCustomerName()))
                .toList();
        assertThat(cancelledOrders).hasSize(1);
        assertThat(cancelledOrders.getFirst().getStatus()).isEqualTo(OrderStatus.CANCELLED);
    }

    private Product createWebProduct(int stockAvailable, BigDecimal unitPrice) {
        Product product = new Product();
        product.setStoreId(defaultStore.getId());
        product.setMerchantId(merchant.getId());
        product.setSku("CHK-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        product.setName("Pieza Artesanal " + UUID.randomUUID().toString().substring(0, 4));
        product.setUnitPrice(unitPrice);
        product.setInitialQuantity(stockAvailable);
        product.setStockAvailable(stockAvailable);
        product.setStockReserved(0);
        product.setChannelVisibility(ChannelVisibility.BOTH);
        product.setActive(true);
        return productRepository.saveAndFlush(product);
    }
}
