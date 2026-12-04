package com.miliuna.api.order.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "app.checkout")
@Getter
@Setter
public class CheckoutProperties {

    private int reservationTtlMinutes = 15;
    private int expirationGraceSeconds = 120;
    private boolean expirationJobEnabled = true;
    private long expirationJobIntervalMs = 60000L;
    private String frontendBaseUrl = "http://localhost:5173";
    private String webhookBaseUrl = "http://localhost:8080";
}
