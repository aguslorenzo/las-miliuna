package com.miliuna.api.order.gateway;

import com.miliuna.api.common.exception.PaymentGatewayException;
import com.miliuna.api.order.config.CheckoutProperties;
import com.miliuna.api.order.config.MercadoPagoProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class MercadoPagoRestClientAdapterTest {

    private MockRestServiceServer mockServer;
    private MercadoPagoRestClientAdapter adapter;

    @BeforeEach
    void setUp() {
        MercadoPagoProperties mpProperties = new MercadoPagoProperties();
        mpProperties.setBaseUrl("https://api.mercadopago.com");
        mpProperties.setAccessToken("TEST-ACCESS-TOKEN-123");

        CheckoutProperties checkoutProperties = new CheckoutProperties();
        checkoutProperties.setFrontendBaseUrl("https://lasmiliyuna.vercel.app");
        checkoutProperties.setWebhookBaseUrl("https://api.lasmiliyuna.com");

        RestClient.Builder builder = RestClient.builder().baseUrl(mpProperties.getBaseUrl());
        mockServer = MockRestServiceServer.bindTo(builder).build();
        adapter = new MercadoPagoRestClientAdapter(builder.build(), mpProperties, checkoutProperties);
    }

    @Test
    void shouldCreatePreferenceWithExpirationAndReturnUrls() {
        UUID orderId = UUID.randomUUID();
        Instant now = Instant.parse("2026-11-30T20:00:00Z");
        Instant expires = now.plusSeconds(900);

        CreatePreferenceCommand command = new CreatePreferenceCommand(
                orderId,
                "WEB-20261130-ABCD",
                "sec-token-1234567890",
                new BigDecimal("18500.00"),
                now,
                expires,
                List.of(new CreatePreferenceCommand.PreferenceItem(
                        "T3-001",
                        "Cuenco Cerámica Artesanal",
                        1,
                        new BigDecimal("18500.00")
                ))
        );

        String expectedReturnUrl = "https://lasmiliyuna.vercel.app/checkout/return?orderNumber=WEB-20261130-ABCD&token=sec-token-1234567890";

        mockServer.expect(requestTo("https://api.mercadopago.com/checkout/preferences"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer TEST-ACCESS-TOKEN-123"))
                .andExpect(jsonPath("$.external_reference").value(orderId.toString()))
                .andExpect(jsonPath("$.expires").value(true))
                .andExpect(jsonPath("$.back_urls.success").value(expectedReturnUrl))
                .andExpect(jsonPath("$.notification_url").value("https://api.lasmiliyuna.com/api/v1/public/webhooks/mercadopago"))
                .andExpect(jsonPath("$.items[0].id").value("T3-001"))
                .andExpect(jsonPath("$.items[0].currency_id").value("ARS"))
                .andExpect(jsonPath("$.items[0].unit_price").value(18500.00))
                .andRespond(withStatus(HttpStatus.CREATED)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("""
                                {
                                  "id": "pref-998877",
                                  "init_point": "https://www.mercadopago.com.ar/checkout/v1/redirect?pref_id=pref-998877"
                                }
                                """));

        PreferenceResult result = adapter.createPreference(command);

        assertThat(result.preferenceId()).isEqualTo("pref-998877");
        assertThat(result.checkoutUrl()).isEqualTo("https://www.mercadopago.com.ar/checkout/v1/redirect?pref_id=pref-998877");
        mockServer.verify();
    }

    @Test
    void shouldThrowPaymentGatewayExceptionWhenCreatePreferenceFails() {
        CreatePreferenceCommand command = new CreatePreferenceCommand(
                UUID.randomUUID(),
                "WEB-20261130-FAIL",
                "tok-fail",
                new BigDecimal("5000.00"),
                Instant.now(),
                Instant.now().plusSeconds(900),
                List.of(new CreatePreferenceCommand.PreferenceItem("T1-01", "Vela Soja", 1, new BigDecimal("5000.00")))
        );

        mockServer.expect(requestTo("https://api.mercadopago.com/checkout/preferences"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withServerError());

        assertThatThrownBy(() -> adapter.createPreference(command))
                .isInstanceOf(PaymentGatewayException.class)
                .hasMessageContaining("MercadoPago");
        mockServer.verify();
    }

    @Test
    void shouldFetchPaymentInfoFromMercadoPagoRestApi() {
        UUID orderId = UUID.randomUUID();

        mockServer.expect(requestTo("https://api.mercadopago.com/v1/payments/987654321"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer TEST-ACCESS-TOKEN-123"))
                .andRespond(withSuccess(
                        """
                        {
                          "id": 987654321,
                          "status": "approved",
                          "external_reference": "%s",
                          "transaction_amount": 24000.00,
                          "currency_id": "ARS"
                        }
                        """.formatted(orderId),
                        MediaType.APPLICATION_JSON
                ));

        PaymentInfoResult info = adapter.getPaymentInfo("987654321");

        assertThat(info.paymentId()).isEqualTo("987654321");
        assertThat(info.status()).isEqualTo("approved");
        assertThat(info.externalReference()).isEqualTo(orderId.toString());
        assertThat(info.transactionAmount()).isEqualByComparingTo("24000.00");
        assertThat(info.currencyId()).isEqualTo("ARS");
        mockServer.verify();
    }
}
