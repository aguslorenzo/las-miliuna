package com.miliuna.api.catalog.api.dto;

import java.util.UUID;

public record PublicMerchantResponse(
        UUID merchantId,
        String brandName,
        String skuPrefix
) {
}
