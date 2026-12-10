package com.miliuna.api.merchant.service;

import com.miliuna.api.catalog.csv.SkuNormalizer;
import com.miliuna.api.common.context.StoreContextResolver;
import com.miliuna.api.common.exception.BusinessConflictException;
import com.miliuna.api.common.exception.ResourceNotFoundException;
import com.miliuna.api.merchant.api.dto.AdminMerchantResponse;
import com.miliuna.api.merchant.api.dto.CreateMerchantRequest;
import com.miliuna.api.merchant.api.dto.UpdateMerchantRequest;
import com.miliuna.api.merchant.domain.Merchant;
import com.miliuna.api.merchant.domain.MerchantRepository;
import com.miliuna.api.merchant.domain.StoreMerchant;
import com.miliuna.api.merchant.domain.StoreMerchantRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class AdminMerchantService {

    private final MerchantRepository merchantRepository;
    private final StoreMerchantRepository storeMerchantRepository;
    private final StoreContextResolver storeContextResolver;

    public AdminMerchantService(
            MerchantRepository merchantRepository,
            StoreMerchantRepository storeMerchantRepository,
            StoreContextResolver storeContextResolver
    ) {
        this.merchantRepository = merchantRepository;
        this.storeMerchantRepository = storeMerchantRepository;
        this.storeContextResolver = storeContextResolver;
    }

    @Transactional
    public AdminMerchantResponse createMerchant(CreateMerchantRequest request) {
        UUID storeId = storeContextResolver.resolveAdminStoreId();
        String normalizedPrefix = SkuNormalizer.normalizePrefix(request.skuPrefix());

        if (storeMerchantRepository.existsByStoreIdAndSkuPrefixIgnoreCase(storeId, normalizedPrefix)) {
            throw new BusinessConflictException(
                    "El prefijo de SKU '" + normalizedPrefix + "' ya está en uso por otro emprendedor en esta tienda."
            );
        }

        Merchant merchant = new Merchant();
        merchant.setDisplayName(request.brandName().trim());
        merchant.setContactPhone(trimToNull(request.contactPhone()));
        merchant.setContactEmail(trimToNull(request.contactEmail()));
        merchant.setNotes(trimToNull(request.notes()));
        merchant.setPublicBio(trimToNull(request.publicBio()));
        merchant.setCoverImageUrl(trimToNull(request.coverImageUrl()));
        merchant.setLocation(trimToNull(request.location()));
        merchant.setInstagramHandle(trimToNull(request.instagramHandle()));
        merchant = merchantRepository.save(merchant);

        StoreMerchant storeMerchant = new StoreMerchant();
        storeMerchant.setStoreId(storeId);
        storeMerchant.setMerchantId(merchant.getId());
        storeMerchant.setSkuPrefix(normalizedPrefix);
        storeMerchant.setMonthlyRentAmount(
                request.monthlySpaceFee() != null ? request.monthlySpaceFee() : BigDecimal.ZERO
        );
        storeMerchant.setCommissionPercentage(
                request.commissionPercentage() != null ? request.commissionPercentage() : BigDecimal.ZERO
        );
        storeMerchant.setFeeDueDay(request.feeDueDay());
        storeMerchant.setActive(request.isActive() == null || request.isActive());
        storeMerchant = storeMerchantRepository.save(storeMerchant);

        return AdminMerchantResponse.from(merchant, storeMerchant);
    }

    @Transactional(readOnly = true)
    public List<AdminMerchantResponse> listMerchants() {
        UUID storeId = storeContextResolver.resolveAdminStoreId();
        List<StoreMerchant> storeMerchants = storeMerchantRepository.findByStoreIdOrderByCreatedAtDesc(storeId);
        if (storeMerchants.isEmpty()) {
            return List.of();
        }

        Set<UUID> merchantIds = storeMerchants.stream()
                .map(StoreMerchant::getMerchantId)
                .collect(Collectors.toSet());

        Map<UUID, Merchant> merchantsById = merchantRepository.findAllById(merchantIds).stream()
                .collect(Collectors.toMap(Merchant::getId, Function.identity()));

        return storeMerchants.stream()
                .filter(sm -> merchantsById.containsKey(sm.getMerchantId()))
                .map(sm -> AdminMerchantResponse.from(merchantsById.get(sm.getMerchantId()), sm))
                .toList();
    }

    @Transactional(readOnly = true)
    public AdminMerchantResponse getMerchant(UUID merchantId) {
        UUID storeId = storeContextResolver.resolveAdminStoreId();
        StoreMerchant storeMerchant = storeMerchantRepository.findByStoreIdAndMerchantId(storeId, merchantId)
                .orElseThrow(() -> new ResourceNotFoundException("Emprendedor no encontrado en la tienda."));
        Merchant merchant = merchantRepository.findById(merchantId)
                .orElseThrow(() -> new ResourceNotFoundException("Emprendedor no encontrado."));
        return AdminMerchantResponse.from(merchant, storeMerchant);
    }

    @Transactional
    public AdminMerchantResponse updateMerchant(UUID merchantId, UpdateMerchantRequest request) {
        UUID storeId = storeContextResolver.resolveAdminStoreId();
        StoreMerchant storeMerchant = storeMerchantRepository.findByStoreIdAndMerchantId(storeId, merchantId)
                .orElseThrow(() -> new ResourceNotFoundException("Emprendedor no encontrado en la tienda."));
        Merchant merchant = merchantRepository.findById(merchantId)
                .orElseThrow(() -> new ResourceNotFoundException("Emprendedor no encontrado."));

        if (request.brandName() != null) {
            String trimmedName = request.brandName().trim();
            if (trimmedName.isEmpty()) {
                throw new IllegalArgumentException("El nombre de marca (brandName) no puede estar vacío");
            }
            merchant.setDisplayName(trimmedName);
        }
        if (request.contactPhone() != null) {
            merchant.setContactPhone(trimToNull(request.contactPhone()));
        }
        if (request.contactEmail() != null) {
            merchant.setContactEmail(trimToNull(request.contactEmail()));
        }
        if (request.notes() != null) {
            merchant.setNotes(trimToNull(request.notes()));
        }
        if (request.publicBio() != null) {
            merchant.setPublicBio(trimToNull(request.publicBio()));
        }
        if (request.coverImageUrl() != null) {
            merchant.setCoverImageUrl(trimToNull(request.coverImageUrl()));
        }
        if (request.location() != null) {
            merchant.setLocation(trimToNull(request.location()));
        }
        if (request.instagramHandle() != null) {
            merchant.setInstagramHandle(trimToNull(request.instagramHandle()));
        }

        if (request.skuPrefix() != null) {
            String normalizedPrefix = SkuNormalizer.normalizePrefix(request.skuPrefix());
            if (storeMerchantRepository.existsByStoreIdAndSkuPrefixIgnoreCaseAndMerchantIdNot(
                    storeId, normalizedPrefix, merchantId
            )) {
                throw new BusinessConflictException(
                        "El prefijo de SKU '" + normalizedPrefix + "' ya está en uso por otro emprendedor en esta tienda."
                );
            }
            storeMerchant.setSkuPrefix(normalizedPrefix);
        }
        if (request.monthlySpaceFee() != null) {
            storeMerchant.setMonthlyRentAmount(request.monthlySpaceFee());
        }
        if (request.commissionPercentage() != null) {
            storeMerchant.setCommissionPercentage(request.commissionPercentage());
        }
        if (request.feeDueDay() != null) {
            storeMerchant.setFeeDueDay(request.feeDueDay());
        }
        if (request.isActive() != null) {
            storeMerchant.setActive(request.isActive());
        }

        merchant = merchantRepository.save(merchant);
        storeMerchant = storeMerchantRepository.save(storeMerchant);
        return AdminMerchantResponse.from(merchant, storeMerchant);
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
