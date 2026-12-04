package com.miliuna.api.auth.api.dto;

import java.util.UUID;

public record CurrentUserResponse(
        UUID userId,
        String email,
        String role,
        UUID storeId,
        String storeName,
        String storeSlug,
        String operationalMode
) {
}
