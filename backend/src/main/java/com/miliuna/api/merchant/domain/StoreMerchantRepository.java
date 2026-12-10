package com.miliuna.api.merchant.domain;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface StoreMerchantRepository extends JpaRepository<StoreMerchant, UUID> {

    Optional<StoreMerchant> findByStoreIdAndMerchantId(UUID storeId, UUID merchantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT sm FROM StoreMerchant sm WHERE sm.storeId = :storeId AND sm.merchantId = :merchantId")
    Optional<StoreMerchant> findByStoreIdAndMerchantIdForUpdate(
            @Param("storeId") UUID storeId,
            @Param("merchantId") UUID merchantId
    );

    List<StoreMerchant> findByStoreIdAndActiveTrue(UUID storeId);

    List<StoreMerchant> findByStoreIdOrderByCreatedAtDesc(UUID storeId);

    boolean existsByStoreIdAndSkuPrefixIgnoreCase(UUID storeId, String skuPrefix);

    Optional<StoreMerchant> findByStoreIdAndSkuPrefixIgnoreCase(UUID storeId, String skuPrefix);

    boolean existsByStoreIdAndSkuPrefixIgnoreCaseAndMerchantIdNot(UUID storeId, String skuPrefix, UUID merchantId);
}
