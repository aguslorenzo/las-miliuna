package com.miliuna.api;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "app.checkout.expiration-job-enabled=false",
                "app.mercadopago.startup-validation-enabled=false"
        }
)
public abstract class AbstractIntegrationTest {

    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine")
            .withDatabaseName("miliuna_test_db")
            .withUsername("test_user")
            .withPassword("test_pass");

    static {
        POSTGRES.start();
    }
}

