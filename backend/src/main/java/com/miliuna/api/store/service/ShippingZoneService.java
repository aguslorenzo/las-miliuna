package com.miliuna.api.store.service;

import com.miliuna.api.common.context.StoreContextResolver;
import com.miliuna.api.common.exception.ResourceNotFoundException;
import com.miliuna.api.store.api.dto.AdminShippingZoneResponse;
import com.miliuna.api.store.api.dto.CreateShippingZoneRequest;
import com.miliuna.api.store.api.dto.ShippingEstimateResponse;
import com.miliuna.api.store.api.dto.UpdateShippingZoneRequest;
import com.miliuna.api.store.domain.ShippingZone;
import com.miliuna.api.store.domain.ShippingZoneRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.RoundingMode;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class ShippingZoneService {

    public static final String UNMATCHED_SHIPPING_LABEL = "Envío a coordinar con la tienda";

    private final ShippingZoneRepository shippingZoneRepository;
    private final StoreContextResolver storeContextResolver;
    private final ZipCodePatternMatcher zipCodePatternMatcher;

    public ShippingZoneService(
            ShippingZoneRepository shippingZoneRepository,
            StoreContextResolver storeContextResolver,
            ZipCodePatternMatcher zipCodePatternMatcher
    ) {
        this.shippingZoneRepository = shippingZoneRepository;
        this.storeContextResolver = storeContextResolver;
        this.zipCodePatternMatcher = zipCodePatternMatcher;
    }

    @Transactional
    public AdminShippingZoneResponse createZone(CreateShippingZoneRequest request) {
        UUID storeId = storeContextResolver.resolveAdminStoreId();
        zipCodePatternMatcher.validateZonePatterns(request.zipCodePatterns());

        ShippingZone zone = new ShippingZone();
        zone.setStoreId(storeId);
        zone.setName(request.name().trim());
        zone.setZipCodePatterns(request.zipCodePatterns().trim());
        zone.setPrice(request.price().setScale(2, RoundingMode.HALF_UP));
        zone.setPriority(request.priority() != null ? request.priority() : 0);
        zone.setActive(request.isActive() != null ? request.isActive() : true);

        ShippingZone saved = shippingZoneRepository.saveAndFlush(zone);
        return AdminShippingZoneResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public List<AdminShippingZoneResponse> listAdminZones() {
        UUID storeId = storeContextResolver.resolveAdminStoreId();
        return shippingZoneRepository.findByStoreIdOrderByPriorityDescNameAsc(storeId).stream()
                .map(AdminShippingZoneResponse::from)
                .toList();
    }

    @Transactional
    public AdminShippingZoneResponse updateZone(UUID zoneId, UpdateShippingZoneRequest request) {
        UUID storeId = storeContextResolver.resolveAdminStoreId();
        ShippingZone zone = shippingZoneRepository.findByIdAndStoreId(zoneId, storeId)
                .orElseThrow(() -> new ResourceNotFoundException("No se encontró la zona de envío con ID: " + zoneId));

        if (request.name() != null) {
            String trimmedName = request.name().trim();
            if (trimmedName.isEmpty()) {
                throw new IllegalArgumentException("El nombre de la zona de envío no puede estar vacío.");
            }
            zone.setName(trimmedName);
        }
        if (request.zipCodePatterns() != null) {
            zipCodePatternMatcher.validateZonePatterns(request.zipCodePatterns());
            zone.setZipCodePatterns(request.zipCodePatterns().trim());
        }
        if (request.price() != null) {
            zone.setPrice(request.price().setScale(2, RoundingMode.HALF_UP));
        }
        if (request.priority() != null) {
            zone.setPriority(request.priority());
        }
        if (request.isActive() != null) {
            zone.setActive(request.isActive());
        }

        ShippingZone updated = shippingZoneRepository.saveAndFlush(zone);
        return AdminShippingZoneResponse.from(updated);
    }

    @Transactional
    public void deactivateZone(UUID zoneId) {
        UUID storeId = storeContextResolver.resolveAdminStoreId();
        ShippingZone zone = shippingZoneRepository.findByIdAndStoreId(zoneId, storeId)
                .orElseThrow(() -> new ResourceNotFoundException("No se encontró la zona de envío con ID: " + zoneId));
        zone.setActive(false);
        shippingZoneRepository.saveAndFlush(zone);
    }

    @Transactional(readOnly = true)
    public ShippingEstimateResponse estimatePublicShipping(HttpServletRequest request, String rawZipCode) {
        UUID storeId = storeContextResolver.resolvePublicStoreId(request);
        return estimateForStore(storeId, rawZipCode);
    }

    @Transactional(readOnly = true)
    public ShippingEstimateResponse estimateForStore(UUID storeId, String rawZipCode) {
        String normalizedZip = zipCodePatternMatcher.normalizeZipDigits(rawZipCode);
        List<ShippingZone> activeZones = shippingZoneRepository.findByStoreIdAndActiveTrueOrderByPriorityDescNameAsc(storeId);
        Optional<ZipCodePatternMatcher.ZoneMatchResult> matchOpt = zipCodePatternMatcher.findBestMatch(normalizedZip, activeZones);

        if (matchOpt.isEmpty()) {
            return new ShippingEstimateResponse(
                    normalizedZip,
                    false,
                    null,
                    null,
                    null,
                    UNMATCHED_SHIPPING_LABEL
            );
        }

        ShippingZone matchedZone = matchOpt.get().zone();
        String label = "Envío estimado (" + matchedZone.getName() + ") — A coordinar despacho por WhatsApp";
        return new ShippingEstimateResponse(
                normalizedZip,
                true,
                matchedZone.getId(),
                matchedZone.getName(),
                matchedZone.getPrice(),
                label
        );
    }
}
