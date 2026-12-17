package com.miliuna.api.order.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class MercadoPagoStartupValidator implements SmartInitializingSingleton {

    private static final Logger log = LoggerFactory.getLogger(MercadoPagoStartupValidator.class);

    static final String DEFAULT_PLACEHOLDER_TOKEN = "TEST-00000000-0000-0000-0000-000000000000";
    static final String DEFAULT_LOCAL_WEBHOOK_SECRET = "local-dev-mp-webhook-secret-key-2026";

    private final MercadoPagoProperties mpProperties;
    private final Environment environment;

    public MercadoPagoStartupValidator(MercadoPagoProperties mpProperties, Environment environment) {
        this.mpProperties = mpProperties;
        this.environment = environment;
    }

    @Override
    public void afterSingletonsInstantiated() {
        validate();
    }

    public void validate() {
        if (!mpProperties.isStartupValidationEnabled()) {
            log.debug("MercadoPago startup validation is disabled.");
            return;
        }
        if (mpProperties.isDemoMode() || environment.acceptsProfiles(Profiles.of("demo"))) {
            log.debug("Skipping MercadoPago credential validation in demo mode/profile.");
            return;
        }

        String token = mpProperties.getAccessToken() != null ? mpProperties.getAccessToken().trim() : "";
        String webhookSecret = mpProperties.getWebhookSecret() != null ? mpProperties.getWebhookSecret().trim() : "";
        List<String> violations = new ArrayList<>();

        if (mpProperties.isLiveMode()) {
            if (token.isBlank() || DEFAULT_PLACEHOLDER_TOKEN.equals(token)) {
                violations.add("MP_ACCESS_TOKEN no está configurado con un token productivo válido en modo live.");
            } else if (token.startsWith("TEST-")) {
                violations.add("MP_ACCESS_TOKEN comienza con 'TEST-' en modo live. Usá credenciales productivas (APP_USR-...) o configurá MP_MODE=sandbox.");
            }
            if (mpProperties.isWebhookSignatureVerificationEnabled()
                    && (webhookSecret.isBlank() || DEFAULT_LOCAL_WEBHOOK_SECRET.equals(webhookSecret))) {
                violations.add("MP_WEBHOOK_SECRET no puede quedar vacío ni con el valor por defecto local en modo live.");
            }
        } else if (mpProperties.isSandboxMode()) {
            if (token.isBlank() || DEFAULT_PLACEHOLDER_TOKEN.equals(token)) {
                violations.add("MP_ACCESS_TOKEN no está configurado con un token real de vendedor de prueba en modo sandbox.");
            }
        }

        if (!violations.isEmpty()) {
            throw new IllegalStateException(
                    "Configuración inválida de MercadoPago (" + mpProperties.getMode() + "): "
                            + String.join(" ", violations)
            );
        }
    }
}
