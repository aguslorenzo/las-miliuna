package com.miliuna.api.common.seed;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.seeder")
@Getter
@Setter
public class SeederProperties {

    private boolean enabled = true;
    private String adminEmail = "admin@lasmiliyuna.com";
    private String adminPassword = "AdminMili123!";
    private String storeWhatsappPhone = "5493510000000";
}
