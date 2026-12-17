package com.miliuna.api.order.gateway;

import com.miliuna.api.common.exception.WebhookAuthenticationException;
import com.miliuna.api.order.config.MercadoPagoProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MercadoPagoSignatureValidatorTest {

    private static final String SECRET = "super-secret-mp-webhook-key-2026";
    private MercadoPagoProperties properties;
    private MercadoPagoSignatureValidator validator;

    @BeforeEach
    void setUp() {
        properties = new MercadoPagoProperties();
        properties.setWebhookSecret(SECRET);
        properties.setWebhookSignatureVerificationEnabled(true);
        validator = new MercadoPagoSignatureValidator(properties);
    }

    @Test
    void shouldAcceptValidHmacSha256SignatureWithRequestId() {
        String dataId = "987654321";
        String requestId = "req-uuid-12345";
        String ts = "1733000000";

        String manifest = MercadoPagoSignatureValidator.buildManifest(dataId, requestId, ts);
        String hmac = MercadoPagoSignatureValidator.computeHmacHex(SECRET, manifest);
        String xSignature = "ts=" + ts + ",v1=" + hmac;

        assertThatCode(() -> validator.validateSignatureOrThrow(xSignature, requestId, dataId))
                .doesNotThrowAnyException();
    }

    @Test
    void shouldRejectTamperedOrMissingSignatureWhenVerificationIsEnabled() {
        assertThatThrownBy(() -> validator.validateSignatureOrThrow(null, "req-1", "987654321"))
                .isInstanceOf(WebhookAuthenticationException.class)
                .hasMessageContaining("Falta el encabezado");

        assertThatThrownBy(() -> validator.validateSignatureOrThrow("ts=1733000000,v1=deadbeef0000", "req-1", "987654321"))
                .isInstanceOf(WebhookAuthenticationException.class)
                .hasMessageContaining("no es válida");
    }

    @Test
    void shouldNormalizeAlphanumericDataIdToLowercaseBeforeHmacValidation() {
        String uppercaseDataId = "PAY-ABC-987654";
        String requestId = "req-uuid-lower";
        String ts = "1733000001";

        String manifest = "id:pay-abc-987654;request-id:req-uuid-lower;ts:1733000001;";
        String hmac = MercadoPagoSignatureValidator.computeHmacHex(SECRET, manifest);
        String xSignature = "ts=" + ts + ",v1=" + hmac;

        assertThatCode(() -> validator.validateSignatureOrThrow(xSignature, requestId, uppercaseDataId))
                .doesNotThrowAnyException();
    }

    @Test
    void shouldSkipVerificationOnlyWhenExplicitlyDisabledForLocalDev() {
        properties.setWebhookSignatureVerificationEnabled(false);
        assertThatCode(() -> validator.validateSignatureOrThrow(null, null, "987654321"))
                .doesNotThrowAnyException();
    }
}
