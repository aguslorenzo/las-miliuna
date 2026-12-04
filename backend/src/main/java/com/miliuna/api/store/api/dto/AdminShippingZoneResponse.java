package com.miliuna.api.store.api.dto;

import com.miliuna.api.store.domain.ShippingZone;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record AdminShippingZoneResponse(
        UUID id,
        UUID storeId,
        String name,
        String zipCodePatterns,
        BigDecimal price,
        int priority,
        boolean isActive,
        Instant createdAt,
        Instant updatedAt
) {
    public static AdminShippingZoneResponse from(ShippingZone zone) {
        return new AdminShippingZoneResponse(
                zone.getId(),
                zone.getStoreId(),
                zone.getName(),
                zone.getZipCodePatterns(),
                zone.getPrice(),
                zone.getPriority(),
                zone.isActive(),
                zone.getCreatedAt(),
                zone.getUpdatedAt()
        );
    }
}
