package com.miliuna.api.order.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MercadoPagoStartupValidatorTest {

    @Test
    void shouldFailFastInLiveModeWithPlaceholderOrTestToken() {
        MercadoPagoProperties props = new MercadoPagoProperties();
        props.setMode("live");
        props.setStartupValidationEnabled(true);
        props.setAccessToken("TEST-1234567890");
        props.setWebhookSecret("real-prod-secret");

        MercadoPagoStartupValidator validator = new MercadoPagoStartupValidator(props, new MockEnvironment());

        assertThatThrownBy(validator::validate)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("MP_ACCESS_TOKEN")
                .hasMessageContaining("TEST-");
    }

    @Test
    void shouldFailFastInLiveModeWithDefaultWebhookSecret() {
        MercadoPagoProperties props = new MercadoPagoProperties();
        props.setMode("live");
        props.setStartupValidationEnabled(true);
        props.setAccessToken("APP_USR-1234567890");
        props.setWebhookSecret(MercadoPagoStartupValidator.DEFAULT_LOCAL_WEBHOOK_SECRET);

        MercadoPagoStartupValidator validator = new MercadoPagoStartupValidator(props, new MockEnvironment());

        assertThatThrownBy(validator::validate)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("MP_WEBHOOK_SECRET");
    }

    @Test
    void shouldFailFastInSandboxModeWithDefaultPlaceholderToken() {
        MercadoPagoProperties props = new MercadoPagoProperties();
        props.setMode("sandbox");
        props.setStartupValidationEnabled(true);
        props.setAccessToken(MercadoPagoStartupValidator.DEFAULT_PLACEHOLDER_TOKEN);

        MercadoPagoStartupValidator validator = new MercadoPagoStartupValidator(props, new MockEnvironment());

        assertThatThrownBy(validator::validate)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("MP_ACCESS_TOKEN")
                .hasMessageContaining("sandbox");
    }

    @Test
    void shouldPassInSandboxModeWithRealTestSellerToken() {
        MercadoPagoProperties props = new MercadoPagoProperties();
        props.setMode("sandbox");
        props.setStartupValidationEnabled(true);
        props.setAccessToken("TEST-9988776655443322-real-sandbox-token");

        MercadoPagoStartupValidator validator = new MercadoPagoStartupValidator(props, new MockEnvironment());

        assertThatCode(validator::validate).doesNotThrowAnyException();
    }

    @Test
    void shouldPassInLiveModeWithValidCredentials() {
        MercadoPagoProperties props = new MercadoPagoProperties();
        props.setMode("live");
        props.setStartupValidationEnabled(true);
        props.setAccessToken("APP_USR-1122334455-prod");
        props.setWebhookSecret("prod-webhook-secret-xyz");

        MercadoPagoStartupValidator validator = new MercadoPagoStartupValidator(props, new MockEnvironment());

        assertThatCode(validator::validate).doesNotThrowAnyException();
    }

    @Test
    void shouldSkipValidationInDemoProfileOrWhenDisabled() {
        MercadoPagoProperties demoProps = new MercadoPagoProperties();
        demoProps.setMode("demo");
        demoProps.setStartupValidationEnabled(true);
        MockEnvironment demoEnv = new MockEnvironment();
        demoEnv.setActiveProfiles("demo");

        assertThatCode(() -> new MercadoPagoStartupValidator(demoProps, demoEnv).validate())
                .doesNotThrowAnyException();

        MercadoPagoProperties disabledProps = new MercadoPagoProperties();
        disabledProps.setMode("live");
        disabledProps.setStartupValidationEnabled(false);

        assertThatCode(() -> new MercadoPagoStartupValidator(disabledProps, new MockEnvironment()).validate())
                .doesNotThrowAnyException();
    }
}
