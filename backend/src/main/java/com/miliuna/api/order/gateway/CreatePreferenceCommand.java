package com.miliuna.api.order.gateway;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record CreatePreferenceCommand(
        UUID orderId,
        String orderNumber,
        String publicAccessToken,
        BigDecimal totalAmount,
        Instant createdAt,
        Instant expiresAt,
        List<PreferenceItem> items
) {
    public record PreferenceItem(
            String id,
            String title,
            int quantity,
            BigDecimal unitPrice
    ) {
    }
}
