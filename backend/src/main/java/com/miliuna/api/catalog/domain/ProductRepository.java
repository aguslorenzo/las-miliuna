package com.miliuna.api.catalog.domain;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProductRepository extends JpaRepository<Product, UUID>, JpaSpecificationExecutor<Product> {

    Optional<Product> findByStoreIdAndSku(UUID storeId, String sku);

    Optional<Product> findByStoreIdAndSkuIgnoreCase(UUID storeId, String sku);

    Optional<Product> findByIdAndStoreId(UUID id, UUID storeId);

    List<Product> findByStoreId(UUID storeId);

    List<Product> findByStoreIdAndMerchantIdAndActiveTrueOrderBySkuAsc(UUID storeId, UUID merchantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Product p WHERE p.storeId = :storeId AND p.id IN :ids ORDER BY p.id ASC")
    List<Product> findAllByStoreIdAndIdInOrderByIdAscForUpdate(
            @Param("storeId") UUID storeId,
            @Param("ids") Collection<UUID> ids
    );

    @Query("""
            SELECT COUNT(p)
            FROM Product p
            WHERE p.storeId = :storeId
              AND p.active = true
              AND p.stockAvailable <= 0
            """)
    long countActiveRedStockByStoreId(@Param("storeId") UUID storeId);

    @Query("""
            SELECT COUNT(p)
            FROM Product p
            WHERE p.storeId = :storeId
              AND p.active = true
              AND p.stockAvailable > 0
              AND p.stockAvailable <= p.lowStockThreshold
            """)
    long countActiveYellowStockByStoreId(@Param("storeId") UUID storeId);
}
