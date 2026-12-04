package com.miliuna.api.store.api.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record ShippingEstimateResponse(
        String zipCode,
        boolean matched,
        UUID zoneId,
        String zoneName,
        BigDecimal estimatedPrice,
        String label
) {
}
