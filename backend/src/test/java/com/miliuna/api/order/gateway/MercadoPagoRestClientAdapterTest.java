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
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class MercadoPagoRestClientAdapterTest {

    private MercadoPagoProperties mpProperties;
    private CheckoutProperties checkoutProperties;
    private MockRestServiceServer mockServer;
    private MercadoPagoRestClientAdapter adapter;

    @BeforeEach
    void setUp() {
        mpProperties = new MercadoPagoProperties();
        mpProperties.setMode("live");
        mpProperties.setBaseUrl("https://api.mercadopago.com");
        mpProperties.setAccessToken("TEST-ACCESS-TOKEN-123");

        checkoutProperties = new CheckoutProperties();
        checkoutProperties.setFrontendBaseUrl("https://lasmiliyuna.pages.dev");
        checkoutProperties.setWebhookBaseUrl("https://api.lasmiliyuna.com");

        RestClient.Builder builder = RestClient.builder().baseUrl(mpProperties.getBaseUrl());
        mockServer = MockRestServiceServer.bindTo(builder).build();
        adapter = new MercadoPagoRestClientAdapter(builder.build(), mpProperties, checkoutProperties);
    }

    @Test
    void shouldCreatePreferenceWithExpirationExcludedOfflineMethodsPayerAndReturnUrls() {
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
                "Sofía Gómez",
                "sofia@example.com",
                List.of(new CreatePreferenceCommand.PreferenceItem(
                        "T3-001",
                        "Cuenco Cerámica Artesanal",
                        1,
                        new BigDecimal("18500.00")
                ))
        );

        String expectedReturnUrl = "https://lasmiliyuna.pages.dev/checkout/return?orderNumber=WEB-20261130-ABCD&token=sec-token-1234567890";

        mockServer.expect(requestTo("https://api.mercadopago.com/checkout/preferences"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer TEST-ACCESS-TOKEN-123"))
                .andExpect(jsonPath("$.external_reference").value(orderId.toString()))
                .andExpect(jsonPath("$.expires").value(true))
                .andExpect(jsonPath("$.auto_return").value("approved"))
                .andExpect(jsonPath("$.statement_descriptor").value("LAS MILIUNA"))
                .andExpect(jsonPath("$.payer.name").value("Sofía Gómez"))
                .andExpect(jsonPath("$.payer.email").value("sofia@example.com"))
                .andExpect(jsonPath("$.payment_methods.excluded_payment_types[0].id").value("ticket"))
                .andExpect(jsonPath("$.payment_methods.excluded_payment_types[1].id").value("atm"))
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
                                  "init_point": "https://www.mercadopago.com.ar/checkout/v1/redirect?pref_id=pref-998877",
                                  "sandbox_init_point": "https://sandbox.mercadopago.com.ar/checkout/v1/redirect?pref_id=pref-998877"
                                }
                                """));

        PreferenceResult result = adapter.createPreference(command);

        assertThat(result.preferenceId()).isEqualTo("pref-998877");
        assertThat(result.checkoutUrl()).isEqualTo("https://www.mercadopago.com.ar/checkout/v1/redirect?pref_id=pref-998877");
        mockServer.verify();
    }

    @Test
    void shouldSelectSandboxInitPointInSandboxModeAndOmitAutoReturnOnLocalhost() {
        mpProperties.setMode("sandbox");
        checkoutProperties.setFrontendBaseUrl("http://localhost:5173");

        UUID orderId = UUID.randomUUID();
        CreatePreferenceCommand command = new CreatePreferenceCommand(
                orderId,
                "WEB-20261130-SBX",
                "tok-sbx",
                new BigDecimal("12000.00"),
                Instant.now(),
                Instant.now().plusSeconds(900),
                "Test Buyer",
                "buyer@test.com",
                List.of(new CreatePreferenceCommand.PreferenceItem("T1-01", "Mate", 1, new BigDecimal("12000.00")))
        );

        mockServer.expect(requestTo("https://api.mercadopago.com/checkout/preferences"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.auto_return").doesNotExist())
                .andRespond(withStatus(HttpStatus.CREATED)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("""
                                {
                                  "id": "pref-sbx-1",
                                  "init_point": "https://www.mercadopago.com.ar/checkout/v1/redirect?pref_id=pref-sbx-1",
                                  "sandbox_init_point": "https://sandbox.mercadopago.com.ar/checkout/v1/redirect?pref_id=pref-sbx-1"
                                }
                                """));

        PreferenceResult result = adapter.createPreference(command);

        assertThat(result.preferenceId()).isEqualTo("pref-sbx-1");
        assertThat(result.checkoutUrl()).isEqualTo("https://sandbox.mercadopago.com.ar/checkout/v1/redirect?pref_id=pref-sbx-1");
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
    void shouldFetchPaymentInfoWithMetadataFromMercadoPagoRestApi() {
        UUID orderId = UUID.randomUUID();

        mockServer.expect(requestTo("https://api.mercadopago.com/v1/payments/987654321"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer TEST-ACCESS-TOKEN-123"))
                .andRespond(withSuccess(
                        """
                        {
                          "id": 987654321,
                          "status": "approved",
                          "status_detail": "accredited",
                          "payment_method_id": "visa",
                          "payment_type_id": "credit_card",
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
        assertThat(info.statusDetail()).isEqualTo("accredited");
        assertThat(info.paymentMethodId()).isEqualTo("visa");
        assertThat(info.paymentTypeId()).isEqualTo("credit_card");
        assertThat(info.externalReference()).isEqualTo(orderId.toString());
        assertThat(info.transactionAmount()).isEqualByComparingTo("24000.00");
        assertThat(info.currencyId()).isEqualTo("ARS");
        mockServer.verify();
    }

    @Test
    void shouldPrioritizeApprovedPaymentOverRejectedInExternalReferenceSearch() {
        UUID orderId = UUID.randomUUID();

        mockServer.expect(requestTo(
                        "https://api.mercadopago.com/v1/payments/search?external_reference=" + orderId
                                + "&sort=date_created&criteria=desc&limit=10"
                ))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer TEST-ACCESS-TOKEN-123"))
                .andRespond(withSuccess(
                        """
                        {
                          "results": [
                            {
                              "id": 222222,
                              "status": "rejected",
                              "status_detail": "cc_rejected_insufficient_amount",
                              "payment_method_id": "master",
                              "payment_type_id": "credit_card",
                              "external_reference": "%s",
                              "transaction_amount": 15000.00,
                              "currency_id": "ARS"
                            },
                            {
                              "id": 111111,
                              "status": "approved",
                              "status_detail": "accredited",
                              "payment_method_id": "visa",
                              "payment_type_id": "debit_card",
                              "external_reference": "%s",
                              "transaction_amount": 15000.00,
                              "currency_id": "ARS"
                            }
                          ]
                        }
                        """.formatted(orderId, orderId),
                        MediaType.APPLICATION_JSON
                ));

        Optional<PaymentInfoResult> resultOpt = adapter.findLatestPaymentByExternalReference(orderId);

        assertThat(resultOpt).isPresent();
        assertThat(resultOpt.get().paymentId()).isEqualTo("111111");
        assertThat(resultOpt.get().status()).isEqualTo("approved");
        assertThat(resultOpt.get().paymentMethodId()).isEqualTo("visa");
        mockServer.verify();
    }
}
