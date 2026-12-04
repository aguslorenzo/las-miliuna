package com.miliuna.api.store.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ShippingZoneRepository extends JpaRepository<ShippingZone, UUID> {

    List<ShippingZone> findByStoreIdAndActiveTrue(UUID storeId);

    List<ShippingZone> findByStoreIdAndActiveTrueOrderByPriorityDescNameAsc(UUID storeId);

    List<ShippingZone> findByStoreIdOrderByPriorityDescNameAsc(UUID storeId);

    Optional<ShippingZone> findByIdAndStoreId(UUID id, UUID storeId);
}
