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

    private String baseUrl = "https://api.mercadopago.com";
    private String accessToken = "TEST-00000000-0000-0000-0000-000000000000";
    private String webhookSecret = "local-dev-mp-webhook-secret-key-2026";
    private boolean webhookSignatureVerificationEnabled = true;
    private int connectTimeoutMs = 5000;
    private int readTimeoutMs = 10000;
}
