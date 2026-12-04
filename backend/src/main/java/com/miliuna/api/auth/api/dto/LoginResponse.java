package com.miliuna.api.auth.api.dto;

import java.util.UUID;

public record LoginResponse(
        String accessToken,
        String tokenType,
        long expiresIn,
        UUID userId,
        String email,
        String role,
        UUID storeId
) {
}
