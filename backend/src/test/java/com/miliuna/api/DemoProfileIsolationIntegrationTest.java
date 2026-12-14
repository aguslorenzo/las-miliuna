package com.miliuna.api;

import com.miliuna.api.order.api.DemoPaymentController;
import com.miliuna.api.order.gateway.DemoPaymentGatewayAdapter;
import com.miliuna.api.order.gateway.MercadoPagoRestClientAdapter;
import com.miliuna.api.order.gateway.PaymentGatewayPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@TestPropertySource(properties = {
        "app.mercadopago.mode=demo"
})
class DemoProfileIsolationIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private PaymentGatewayPort paymentGatewayPort;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();
    }

    @Test
    void shouldNotExposeDemoSimulatorOrOrphanPaymentGatewayWhenDemoProfileIsInactive() throws Exception {
        assertThat(webApplicationContext.getBeansOfType(DemoPaymentController.class)).isEmpty();
        assertThat(webApplicationContext.getBeansOfType(DemoPaymentGatewayAdapter.class)).isEmpty();
        assertThat(paymentGatewayPort).isInstanceOf(MercadoPagoRestClientAdapter.class);

        mockMvc.perform(post("/api/v1/public/demo/orders/MLU-0001/simulate-payment")
                        .param("token", "any-token")
                        .param("outcome", "approved"))
                .andExpect(status().isNotFound());
    }
}
