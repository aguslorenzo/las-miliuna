package com.miliuna.api.order.config;

import com.miliuna.api.order.gateway.MercadoPagoRestClientAdapter;
import com.miliuna.api.order.gateway.PaymentGatewayPort;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class PaymentGatewayConfig {

    @Bean
    @ConditionalOnMissingBean(PaymentGatewayPort.class)
    public PaymentGatewayPort mercadoPagoRestClientAdapter(
            MercadoPagoProperties mpProperties,
            CheckoutProperties checkoutProperties
    ) {
        return new MercadoPagoRestClientAdapter(mpProperties, checkoutProperties);
    }
}
