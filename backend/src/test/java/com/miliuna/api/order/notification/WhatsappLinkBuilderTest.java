package com.miliuna.api.order.notification;

import com.miliuna.api.order.domain.FulfillmentType;
import com.miliuna.api.order.domain.Order;
import com.miliuna.api.order.domain.OrderItem;
import com.miliuna.api.order.domain.OrderStatus;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class WhatsappLinkBuilderTest {

    @Test
    void shouldBuildSanitizedWaMeUrlWithOrderItemsAndMpPaymentId() {
        WhatsappLinkBuilder builder = new WhatsappLinkBuilder();

        Order order = new Order();
        order.setOrderNumber("WEB-20261130-A1B2");
        order.setStatus(OrderStatus.PAID_PENDING_DISPATCH);
        order.setMpPaymentId("9988776655");
        order.setFulfillmentType(FulfillmentType.SHIPPING);
        order.setSubtotalAmount(new BigDecimal("24000.00"));
        order.setShippingAmount(new BigDecimal("4500.00"));
        order.setTotalAmount(new BigDecimal("24000.00"));
        order.setCustomerName("Ana Pérez");
        order.setCustomerPhone("351-555-1234");
        order.setShippingAddress(Map.of("zipCode", "5000", "city", "Córdoba"));

        OrderItem item = new OrderItem();
        item.setProductNameSnapshot("Cuenco Cerámica");
        item.setSkuSnapshot("T3-C1");
        item.setQuantity(2);
        item.setUnitPriceSnapshot(new BigDecimal("12000.00"));
        item.setSubtotalAmount(new BigDecimal("24000.00"));

        String url = builder.buildOrderCoordinationUrl("+54 9 351 123-4567", order, List.of(item));

        assertThat(url).startsWith("https://wa.me/5493511234567?text=");
        String decodedText = URLDecoder.decode(url.substring("https://wa.me/5493511234567?text=".length()), StandardCharsets.UTF_8);
        assertThat(decodedText)
                .contains("WEB-20261130-A1B2")
                .contains("MP #9988776655")
                .contains("2x Cuenco Cerámica (T3-C1)")
                .contains("24000.00")
                .contains("4500.00")
                .contains("CP 5000")
                .contains("Ana Pérez");
    }
}
