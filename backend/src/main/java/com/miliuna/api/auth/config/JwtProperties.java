package com.miliuna.api.auth.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "app.security.jwt")
@Getter
@Setter
public class JwtProperties {

    private String secret = "las-mili-y-una-local-dev-jwt-secret-key-at-least-32-bytes-long-2026";
    private Duration expiration = Duration.ofHours(12);
    private String issuer = "las-miliuna-api";
}
