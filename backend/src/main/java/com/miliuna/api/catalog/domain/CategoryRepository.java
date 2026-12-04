package com.miliuna.api.catalog.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CategoryRepository extends JpaRepository<Category, UUID> {

    Optional<Category> findByStoreIdAndSlug(UUID storeId, String slug);

    Optional<Category> findByStoreIdAndSlugIgnoreCase(UUID storeId, String slug);

    Optional<Category> findByIdAndStoreId(UUID id, UUID storeId);

    List<Category> findByStoreIdAndActiveTrue(UUID storeId);

    List<Category> findByStoreIdAndActiveTrueOrderByNameAsc(UUID storeId);

    List<Category> findByStoreIdOrderByNameAsc(UUID storeId);

    boolean existsByStoreIdAndSlugIgnoreCase(UUID storeId, String slug);

    boolean existsByStoreIdAndSlugIgnoreCaseAndIdNot(UUID storeId, String slug, UUID id);
}
