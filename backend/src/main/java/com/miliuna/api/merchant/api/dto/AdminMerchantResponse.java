package com.miliuna.api.merchant.api.dto;

import com.miliuna.api.merchant.domain.Merchant;
import com.miliuna.api.merchant.domain.StoreMerchant;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record AdminMerchantResponse(
        UUID merchantId,
        UUID storeMerchantId,
        UUID storeId,
        String brandName,
        String skuPrefix,
        String contactPhone,
        String contactEmail,
        String notes,
        String publicBio,
        String coverImageUrl,
        String location,
        String instagramHandle,
        BigDecimal monthlySpaceFee,
        BigDecimal commissionPercentage,
        Integer feeDueDay,
        boolean isActive,
        Instant createdAt,
        Instant updatedAt
) {

    public static AdminMerchantResponse from(Merchant merchant, StoreMerchant storeMerchant) {
        return new AdminMerchantResponse(
                merchant.getId(),
                storeMerchant.getId(),
                storeMerchant.getStoreId(),
                merchant.getDisplayName(),
                storeMerchant.getSkuPrefix(),
                merchant.getContactPhone(),
                merchant.getContactEmail(),
                merchant.getNotes(),
                merchant.getPublicBio(),
                merchant.getCoverImageUrl(),
                merchant.getLocation(),
                merchant.getInstagramHandle(),
                storeMerchant.getMonthlyRentAmount(),
                storeMerchant.getCommissionPercentage(),
                storeMerchant.getFeeDueDay(),
                storeMerchant.isActive(),
                storeMerchant.getCreatedAt(),
                storeMerchant.getUpdatedAt()
        );
    }
}
