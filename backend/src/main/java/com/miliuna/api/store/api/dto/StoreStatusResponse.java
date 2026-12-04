package com.miliuna.api.store.api.dto;

import com.miliuna.api.store.domain.OperationalMode;

import java.time.Instant;
import java.util.UUID;

public record StoreStatusResponse(
        UUID storeId,
        String name,
        String slug,
        OperationalMode operationalMode,
        boolean onlineStoreOpen,
        String message,
        Instant updatedAt
) {
}
