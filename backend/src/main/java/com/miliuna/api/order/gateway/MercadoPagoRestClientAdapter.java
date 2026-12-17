package com.miliuna.api.order.gateway;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.miliuna.api.common.exception.PaymentGatewayException;
import com.miliuna.api.order.config.CheckoutProperties;
import com.miliuna.api.order.config.MercadoPagoProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Duration;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public class MercadoPagoRestClientAdapter implements PaymentGatewayPort {

    private static final String STATEMENT_DESCRIPTOR = "LAS MILIUNA";
    private static final DateTimeFormatter MP_DATE_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSXXX").withZone(ZoneOffset.UTC);

    private final RestClient restClient;
    private final MercadoPagoProperties mpProperties;
    private final CheckoutProperties checkoutProperties;

    @Autowired
    public MercadoPagoRestClientAdapter(
            MercadoPagoProperties mpProperties,
            CheckoutProperties checkoutProperties
    ) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofMillis(mpProperties.getConnectTimeoutMs()));
        requestFactory.setReadTimeout(Duration.ofMillis(mpProperties.getReadTimeoutMs()));

        this.restClient = RestClient.builder()
                .baseUrl(mpProperties.getBaseUrl())
                .requestFactory(requestFactory)
                .build();
        this.mpProperties = mpProperties;
        this.checkoutProperties = checkoutProperties;
    }

    public MercadoPagoRestClientAdapter(
            RestClient restClient,
            MercadoPagoProperties mpProperties,
            CheckoutProperties checkoutProperties
    ) {
        this.restClient = restClient;
        this.mpProperties = mpProperties;
        this.checkoutProperties = checkoutProperties;
    }

    @Override
    public PreferenceResult createPreference(CreatePreferenceCommand command) {
        String returnUrl = buildReturnUrl(command.orderNumber(), command.publicAccessToken());
        String webhookUrl = buildWebhookUrl();

        List<Map<String, Object>> itemsPayload = command.items().stream()
                .map(item -> {
                    Map<String, Object> map = new LinkedHashMap<>();
                    map.put("id", item.id());
                    map.put("title", item.title());
                    map.put("quantity", item.quantity());
                    map.put("currency_id", "ARS");
                    map.put("unit_price", item.unitPrice());
                    return map;
                })
                .toList();

        Map<String, Object> backUrls = Map.of(
                "success", returnUrl,
                "failure", returnUrl,
                "pending", returnUrl
        );

        Map<String, Object> paymentMethods = Map.of(
                "excluded_payment_types", List.of(
                        Map.of("id", "ticket"),
                        Map.of("id", "atm")
                )
        );

        Map<String, Object> requestBody = new LinkedHashMap<>();
        requestBody.put("external_reference", command.orderId().toString());
        requestBody.put("items", itemsPayload);
        requestBody.put("back_urls", backUrls);
        if (!isLocalFrontendUrl(checkoutProperties.getFrontendBaseUrl())) {
            requestBody.put("auto_return", "approved");
        }
        requestBody.put("notification_url", webhookUrl);
        requestBody.put("statement_descriptor", STATEMENT_DESCRIPTOR);
        requestBody.put("payment_methods", paymentMethods);
        requestBody.put("expires", true);
        requestBody.put("expiration_date_from", MP_DATE_FORMATTER.format(command.createdAt()));
        requestBody.put("expiration_date_to", MP_DATE_FORMATTER.format(command.expiresAt()));

        Map<String, Object> payer = buildPayer(command.payerName(), command.payerEmail());
        if (!payer.isEmpty()) {
            requestBody.put("payer", payer);
        }

        try {
            MpPreferenceResponse response = restClient.post()
                    .uri("/checkout/preferences")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + mpProperties.getAccessToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(requestBody)
                    .retrieve()
                    .body(MpPreferenceResponse.class);

            if (response == null || response.id() == null || response.id().isBlank()) {
                throw new PaymentGatewayException("MercadoPago devolvió una respuesta vacía al crear la preferencia de pago.");
            }
            String checkoutUrl = resolveCheckoutUrl(response);
            if (checkoutUrl == null || checkoutUrl.isBlank()) {
                throw new PaymentGatewayException("MercadoPago no devolvió una URL de pago válida (init_point).");
            }
            return new PreferenceResult(response.id(), checkoutUrl);
        } catch (PaymentGatewayException ex) {
            throw ex;
        } catch (RestClientException ex) {
            throw new PaymentGatewayException(
                    "No fue posible comunicarse con MercadoPago para generar el link de pago. Por favor, intentá nuevamente.",
                    ex
            );
        }
    }

    @Override
    public PaymentInfoResult getPaymentInfo(String paymentId) {
        if (paymentId == null || paymentId.isBlank()) {
            throw new PaymentGatewayException("El identificador de pago de MercadoPago es inválido.");
        }
        try {
            MpPaymentResponse response = restClient.get()
                    .uri("/v1/payments/{id}", paymentId.trim())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + mpProperties.getAccessToken())
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .body(MpPaymentResponse.class);

            if (response == null || response.id() == null) {
                throw new PaymentGatewayException("MercadoPago devolvió una respuesta vacía al consultar el pago " + paymentId);
            }
            return toPaymentInfoResult(response);
        } catch (PaymentGatewayException ex) {
            throw ex;
        } catch (RestClientException ex) {
            throw new PaymentGatewayException(
                    "No fue posible verificar el estado del pago " + paymentId + " en MercadoPago.",
                    ex
            );
        }
    }

    @Override
    public Optional<PaymentInfoResult> findLatestPaymentByExternalReference(UUID orderId) {
        if (orderId == null) {
            return Optional.empty();
        }
        try {
            MpPaymentSearchResponse response = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/v1/payments/search")
                            .queryParam("external_reference", orderId.toString())
                            .queryParam("sort", "date_created")
                            .queryParam("criteria", "desc")
                            .queryParam("limit", 10)
                            .build())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + mpProperties.getAccessToken())
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .body(MpPaymentSearchResponse.class);

            if (response == null || response.results() == null || response.results().isEmpty()) {
                return Optional.empty();
            }

            List<MpPaymentResponse> validResults = response.results().stream()
                    .filter(r -> r != null && r.id() != null)
                    .toList();
            if (validResults.isEmpty()) {
                return Optional.empty();
            }

            // Always prioritize an approved payment over rejected/pending attempts
            MpPaymentResponse selected = validResults.stream()
                    .filter(r -> "approved".equalsIgnoreCase(r.status() != null ? r.status().trim() : ""))
                    .findFirst()
                    .orElse(validResults.getFirst());

            return Optional.of(toPaymentInfoResult(selected));
        } catch (RestClientException ex) {
            throw new PaymentGatewayException(
                    "No fue posible consultar los pagos de la orden " + orderId + " en MercadoPago.",
                    ex
            );
        }
    }

    private PaymentInfoResult toPaymentInfoResult(MpPaymentResponse response) {
        return new PaymentInfoResult(
                String.valueOf(response.id()),
                response.status(),
                response.externalReference(),
                response.transactionAmount(),
                response.currencyId(),
                response.statusDetail(),
                response.paymentMethodId(),
                response.paymentTypeId()
        );
    }

    private String resolveCheckoutUrl(MpPreferenceResponse response) {
        boolean hasInitPoint = response.initPoint() != null && !response.initPoint().isBlank();
        boolean hasSandboxInitPoint = response.sandboxInitPoint() != null && !response.sandboxInitPoint().isBlank();
        if (mpProperties.isSandboxMode()) {
            return hasSandboxInitPoint ? response.sandboxInitPoint() : response.initPoint();
        }
        return hasInitPoint ? response.initPoint() : response.sandboxInitPoint();
    }

    private boolean isLocalFrontendUrl(String url) {
        if (url == null || url.isBlank()) {
            return true;
        }
        try {
            URI uri = URI.create(url.trim());
            String host = uri.getHost();
            if (host == null) {
                return true;
            }
            String normalizedHost = host.toLowerCase(Locale.ROOT);
            return "localhost".equals(normalizedHost) || "127.0.0.1".equals(normalizedHost);
        } catch (IllegalArgumentException ex) {
            return true;
        }
    }

    private Map<String, Object> buildPayer(String payerName, String payerEmail) {
        Map<String, Object> payer = new LinkedHashMap<>();
        if (payerName != null && !payerName.isBlank()) {
            payer.put("name", payerName.trim());
        }
        if (payerEmail != null && !payerEmail.isBlank()) {
            payer.put("email", payerEmail.trim());
        }
        return payer;
    }

    private String buildReturnUrl(String orderNumber, String publicAccessToken) {
        String base = checkoutProperties.getFrontendBaseUrl().replaceAll("/+$", "");
        return base + "/checkout/return?orderNumber=" + orderNumber + "&token=" + publicAccessToken;
    }

    private String buildWebhookUrl() {
        String base = checkoutProperties.getWebhookBaseUrl().replaceAll("/+$", "");
        return base + "/api/v1/public/webhooks/mercadopago";
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record MpPreferenceResponse(
            @JsonProperty("id") String id,
            @JsonProperty("init_point") String initPoint,
            @JsonProperty("sandbox_init_point") String sandboxInitPoint
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record MpPaymentSearchResponse(
            @JsonProperty("results") List<MpPaymentResponse> results
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record MpPaymentResponse(
            @JsonProperty("id") Object id,
            @JsonProperty("status") String status,
            @JsonProperty("status_detail") String statusDetail,
            @JsonProperty("payment_method_id") String paymentMethodId,
            @JsonProperty("payment_type_id") String paymentTypeId,
            @JsonProperty("external_reference") String externalReference,
            @JsonProperty("transaction_amount") BigDecimal transactionAmount,
            @JsonProperty("currency_id") String currencyId
    ) {
    }
}
