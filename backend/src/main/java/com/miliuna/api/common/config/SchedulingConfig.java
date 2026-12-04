package com.miliuna.api.common.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
@ConditionalOnProperty(
        name = "app.checkout.expiration-job-enabled",
        havingValue = "true",
        matchIfMissing = true
)
public class SchedulingConfig {
}
