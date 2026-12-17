package com.miliuna.api.order.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "app.mercadopago")
@Getter
@Setter
public class MercadoPagoProperties {

    private String mode = "live";
    private String baseUrl = "https://api.mercadopago.com";
    private String accessToken = "TEST-00000000-0000-0000-0000-000000000000";
    private String webhookSecret = "local-dev-mp-webhook-secret-key-2026";
    private boolean webhookSignatureVerificationEnabled = true;
    private boolean startupValidationEnabled = true;
    private int syncCooldownSeconds = 8;
    private int connectTimeoutMs = 5000;
    private int readTimeoutMs = 10000;

    public boolean isSandboxMode() {
        return "sandbox".equalsIgnoreCase(mode != null ? mode.trim() : "");
    }

    public boolean isDemoMode() {
        return "demo".equalsIgnoreCase(mode != null ? mode.trim() : "");
    }

    public boolean isLiveMode() {
        return !isSandboxMode() && !isDemoMode();
    }
}
