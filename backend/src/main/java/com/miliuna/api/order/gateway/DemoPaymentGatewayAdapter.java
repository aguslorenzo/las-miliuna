package com.miliuna.api.order.gateway;

import com.miliuna.api.order.config.CheckoutProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
@Profile("demo")
@ConditionalOnProperty(prefix = "app.mercadopago", name = "mode", havingValue = "demo")
public class DemoPaymentGatewayAdapter implements PaymentGatewayPort {

    private final CheckoutProperties checkoutProperties;

    public DemoPaymentGatewayAdapter(CheckoutProperties checkoutProperties) {
        this.checkoutProperties = checkoutProperties;
    }

    @Override
    public PreferenceResult createPreference(CreatePreferenceCommand command) {
        String base = checkoutProperties.getFrontendBaseUrl().replaceAll("/+$", "");
        String checkoutUrl = base
                + "/checkout/return?orderNumber=" + command.orderNumber()
                + "&token=" + command.publicAccessToken()
                + "&demo=true";
        String preferenceId = "DEMO-PREF-" + command.orderNumber();
        return new PreferenceResult(preferenceId, checkoutUrl);
    }

    @Override
    public PaymentInfoResult getPaymentInfo(String paymentId) {
        return new PaymentInfoResult(
                paymentId,
                "approved",
                null,
                BigDecimal.ZERO,
                "ARS"
        );
    }
}
