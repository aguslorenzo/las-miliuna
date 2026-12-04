package com.miliuna.api.order.notification;

import com.miliuna.api.order.domain.FulfillmentType;
import com.miliuna.api.order.domain.Order;
import com.miliuna.api.order.domain.OrderItem;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@Component
public class WhatsappLinkBuilder {

    private static final String DEFAULT_FALLBACK_PHONE = "5493510000000";

    public String buildOrderCoordinationUrl(String rawStoreWhatsappPhone, Order order, List<OrderItem> items) {
        String digitsPhone = sanitizePhone(rawStoreWhatsappPhone);
        String message = buildMessageText(order, items);
        String encoded = URLEncoder.encode(message, StandardCharsets.UTF_8)
                .replace("+", "%20");
        return "https://wa.me/" + digitsPhone + "?text=" + encoded;
    }

    public String sanitizePhone(String rawPhone) {
        if (rawPhone == null || rawPhone.isBlank()) {
            return DEFAULT_FALLBACK_PHONE;
        }
        String digits = rawPhone.replaceAll("[^0-9]", "");
        return digits.isEmpty() ? DEFAULT_FALLBACK_PHONE : digits;
    }

    public String buildMessageText(Order order, List<OrderItem> items) {
        StringBuilder sb = new StringBuilder();
        sb.append("¡Hola Mili! Realicé la compra *#").append(order.getOrderNumber()).append("* en la tienda web.\n");
        sb.append("• Estado: ").append(order.getStatus().name());
        if (order.getMpPaymentId() != null && !order.getMpPaymentId().isBlank()) {
            sb.append(" (MP #").append(order.getMpPaymentId()).append(")");
        }
        sb.append("\n");

        if (items != null && !items.isEmpty()) {
            sb.append("• Productos:\n");
            for (OrderItem item : items) {
                sb.append("  - ")
                        .append(item.getQuantity())
                        .append("x ")
                        .append(item.getProductNameSnapshot())
                        .append(" (")
                        .append(item.getSkuSnapshot())
                        .append(") $")
                        .append(formatMoney(item.getSubtotalAmount()))
                        .append("\n");
            }
        }

        sb.append("• Total abonado en productos: $").append(formatMoney(order.getTotalAmount())).append("\n");

        if (order.getFulfillmentType() == FulfillmentType.STORE_PICKUP) {
            sb.append("• Entrega: Retiro en el local físico\n");
        } else {
            sb.append("• Entrega: Envío a domicilio");
            if (order.getShippingAmount() != null && order.getShippingAmount().compareTo(BigDecimal.ZERO) > 0) {
                sb.append(" (Estimado informativo: $").append(formatMoney(order.getShippingAmount())).append(")");
            } else {
                sb.append(" (Costo de envío a coordinar)");
            }
            Map<String, Object> address = order.getShippingAddress();
            if (address != null) {
                Object zip = address.get("zipCode");
                Object city = address.get("city");
                if (zip != null || city != null) {
                    sb.append(" - ");
                    if (city != null) {
                        sb.append(city).append(" ");
                    }
                    if (zip != null) {
                        sb.append("(CP ").append(zip).append(")");
                    }
                }
            }
            sb.append("\n");
        }

        if (order.getCustomerName() != null && !order.getCustomerName().isBlank()) {
            sb.append("• Cliente: ").append(order.getCustomerName());
            if (order.getCustomerPhone() != null && !order.getCustomerPhone().isBlank()) {
                sb.append(" (").append(order.getCustomerPhone()).append(")");
            }
            sb.append("\n");
        }

        sb.append("Te escribo para coordinar la entrega.");
        return sb.toString();
    }

    private String formatMoney(BigDecimal amount) {
        if (amount == null) {
            return "0.00";
        }
        return amount.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }
}
