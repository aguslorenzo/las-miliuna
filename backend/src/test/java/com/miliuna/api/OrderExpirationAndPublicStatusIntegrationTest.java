package com.miliuna.api;

import com.miliuna.api.catalog.domain.ChannelVisibility;
import com.miliuna.api.catalog.domain.Product;
import com.miliuna.api.catalog.domain.ProductRepository;
import com.miliuna.api.merchant.domain.Merchant;
import com.miliuna.api.merchant.domain.MerchantRepository;
import com.miliuna.api.merchant.domain.StoreMerchant;
import com.miliuna.api.merchant.domain.StoreMerchantRepository;
import com.miliuna.api.order.domain.Order;
import com.miliuna.api.order.domain.OrderRepository;
import com.miliuna.api.order.domain.OrderStatus;
import com.miliuna.api.order.gateway.PaymentGatewayPort;
import com.miliuna.api.order.gateway.PreferenceResult;
import com.miliuna.api.order.job.OrderReservationExpirationScheduler;
import com.miliuna.api.store.domain.Store;
import com.miliuna.api.store.domain.StoreRepository;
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
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class OrderExpirationAndPublicStatusIntegrationTest extends AbstractIntegrationTest {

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
    private OrderRepository orderRepository;

    @Autowired
    private OrderReservationExpirationScheduler expirationScheduler;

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
        this.defaultStore.setWhatsappPhone("+54 9 351 123-4567");
        this.defaultStore = storeRepository.saveAndFlush(this.defaultStore);

        Merchant m = new Merchant();
        m.setDisplayName("Emprendedor TTL " + UUID.randomUUID());
        this.merchant = merchantRepository.saveAndFlush(m);

        StoreMerchant sm = new StoreMerchant();
        sm.setStoreId(defaultStore.getId());
        sm.setMerchantId(merchant.getId());
        sm.setSkuPrefix("TTL" + UUID.randomUUID().toString().substring(0, 4).toUpperCase());
        sm.setCommissionPercentage(new BigDecimal("10.00"));
        storeMerchantRepository.saveAndFlush(sm);
    }

    @Test
    void shouldExpireOverduePendingOrdersInIsolatedTransactionsAndReleaseReservedStock() throws Exception {
        Product overdueProduct1 = createProduct(1, new BigDecimal("12000.00"));
        Product overdueProduct2 = createProduct(2, new BigDecimal("8000.00"));
        Product activeProduct = createProduct(1, new BigDecimal("15000.00"));

        UUID overdueOrder1Id = createPendingOrder(overdueProduct1, 1);
        UUID overdueOrder2Id = createPendingOrder(overdueProduct2, 2);
        UUID activeOrderId = createPendingOrder(activeProduct, 1);

        // Backdate overdue orders beyond TTL + grace period (e.g., expired 10 minutes ago)
        Order overdue1 = orderRepository.findById(overdueOrder1Id).orElseThrow();
        overdue1.setReservationExpiresAt(Instant.now().minus(10, ChronoUnit.MINUTES));
        orderRepository.saveAndFlush(overdue1);

        Order overdue2 = orderRepository.findById(overdueOrder2Id).orElseThrow();
        overdue2.setReservationExpiresAt(Instant.now().minus(5, ChronoUnit.MINUTES));
        orderRepository.saveAndFlush(overdue2);

        // Invoke scheduler method directly
        int expiredCount = expirationScheduler.expireOverdueReservations();
        assertThat(expiredCount).isGreaterThanOrEqualTo(2);

        Order afterOverdue1 = orderRepository.findById(overdueOrder1Id).orElseThrow();
        assertThat(afterOverdue1.getStatus()).isEqualTo(OrderStatus.EXPIRED);

        Order afterOverdue2 = orderRepository.findById(overdueOrder2Id).orElseThrow();
        assertThat(afterOverdue2.getStatus()).isEqualTo(OrderStatus.EXPIRED);

        Order afterActive = orderRepository.findById(activeOrderId).orElseThrow();
        assertThat(afterActive.getStatus()).isEqualTo(OrderStatus.PENDING_PAYMENT);

        Product released1 = productRepository.findById(overdueProduct1.getId()).orElseThrow();
        assertThat(released1.getStockAvailable()).isEqualTo(1);
        assertThat(released1.getStockReserved()).isEqualTo(0);

        Product released2 = productRepository.findById(overdueProduct2.getId()).orElseThrow();
        assertThat(released2.getStockAvailable()).isEqualTo(2);
        assertThat(released2.getStockReserved()).isEqualTo(0);

        Product stillReserved = productRepository.findById(activeProduct.getId()).orElseThrow();
        assertThat(stillReserved.getStockAvailable()).isEqualTo(0);
        assertThat(stillReserved.getStockReserved()).isEqualTo(1);
    }

    @Test
    void shouldReturnPublicOrderStatusWithWhatsappUrlWhenTokenIsValidAndRejectWith404WhenTokenIsInvalidOrMissing() throws Exception {
        Product product = createProduct(1, new BigDecimal("19500.00"));
        UUID orderId = createPendingOrder(product, 1);

        Order order = orderRepository.findById(orderId).orElseThrow();
        order.setStatus(OrderStatus.PAID_PENDING_DISPATCH);
        order.setMpPaymentId("9988776655");
        order.setPaidAt(Instant.now());
        orderRepository.saveAndFlush(order);

        // 1. Valid token -> 200 OK with order details & wa.me link
        mockMvc.perform(get("/api/v1/public/orders/" + order.getOrderNumber())
                        .param("token", order.getPublicAccessToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderId").value(order.getId().toString()))
                .andExpect(jsonPath("$.orderNumber").value(order.getOrderNumber()))
                .andExpect(jsonPath("$.status").value("PAID_PENDING_DISPATCH"))
                .andExpect(jsonPath("$.mpPaymentId").value("9988776655"))
                .andExpect(jsonPath("$.totalAmount").value(19500.00))
                .andExpect(jsonPath("$.items[0].sku").value(product.getSku()))
                .andExpect(jsonPath("$.whatsappUrl").value(org.hamcrest.Matchers.startsWith("https://wa.me/5493511234567?text=")))
                .andExpect(jsonPath("$.whatsappUrl").value(org.hamcrest.Matchers.containsString(order.getOrderNumber())))
                .andExpect(jsonPath("$.whatsappUrl").value(org.hamcrest.Matchers.containsString("9988776655")));

        // 2. Wrong token -> 404 Not Found (prevents PII enumeration)
        mockMvc.perform(get("/api/v1/public/orders/" + order.getOrderNumber())
                        .param("token", "invalid-token-attempt"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.errorCode").value("RESOURCE_NOT_FOUND"));

        // 3. Missing token -> 404 Not Found
        mockMvc.perform(get("/api/v1/public/orders/" + order.getOrderNumber()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.errorCode").value("RESOURCE_NOT_FOUND"));
    }

    private UUID createPendingOrder(Product product, int quantity) throws Exception {
        when(paymentGatewayPort.createPreference(any()))
                .thenReturn(new PreferenceResult("pref-" + UUID.randomUUID(), "https://mp.test/pay"));

        String payload = """
                {
                  "items": [{"productId": "%s", "quantity": %d}],
                  "fulfillmentType": "SHIPPING",
                  "customerName": "Cliente Orden Pública",
                  "customerPhone": "3516667788",
                  "shippingAddress": {
                    "street": "San Martín 500",
                    "city": "Córdoba",
                    "province": "Córdoba",
                    "zipCode": "5000"
                  }
                }
                """.formatted(product.getId(), quantity);

        MvcResult result = mockMvc.perform(post("/api/v1/public/checkout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andReturn();

        String orderIdStr = result.getResponse().getContentAsString()
                .split("\"orderId\":\"")[1].split("\"")[0];
        return UUID.fromString(orderIdStr);
    }

    private Product createProduct(int stockAvailable, BigDecimal unitPrice) {
        Product product = new Product();
        product.setStoreId(defaultStore.getId());
        product.setMerchantId(merchant.getId());
        product.setSku("TTL-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        product.setName("Pieza TTL " + UUID.randomUUID().toString().substring(0, 4));
        product.setUnitPrice(unitPrice);
        product.setInitialQuantity(stockAvailable);
        product.setStockAvailable(stockAvailable);
        product.setStockReserved(0);
        product.setChannelVisibility(ChannelVisibility.BOTH);
        product.setActive(true);
        return productRepository.saveAndFlush(product);
    }
}
