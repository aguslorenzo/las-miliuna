package com.miliuna.api.pos.service;

import com.miliuna.api.catalog.domain.Product;
import com.miliuna.api.catalog.domain.ProductRepository;
import com.miliuna.api.catalog.domain.ProductSpecifications;
import com.miliuna.api.common.context.StoreContextResolver;
import com.miliuna.api.merchant.domain.Merchant;
import com.miliuna.api.merchant.domain.MerchantRepository;
import com.miliuna.api.pos.api.dto.PosProductResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class PosProductQueryService {

    private final StoreContextResolver storeContextResolver;
    private final ProductRepository productRepository;
    private final MerchantRepository merchantRepository;

    public PosProductQueryService(
            StoreContextResolver storeContextResolver,
            ProductRepository productRepository,
            MerchantRepository merchantRepository
    ) {
        this.storeContextResolver = storeContextResolver;
        this.productRepository = productRepository;
        this.merchantRepository = merchantRepository;
    }

    @Transactional(readOnly = true)
    public Page<PosProductResponse> searchProducts(String sku, String q, UUID merchantId, Pageable pageable) {
        UUID storeId = storeContextResolver.resolveAdminStoreId();
        String normalizedSku = normalizeSearchSku(sku);

        Page<Product> page = productRepository.findAll(
                ProductSpecifications.forPosSearch(storeId, normalizedSku, q, merchantId),
                pageable
        );

        Set<UUID> merchantIds = page.getContent().stream()
                .map(Product::getMerchantId)
                .collect(Collectors.toSet());

        Map<UUID, String> merchantNamesById = merchantRepository.findAllById(merchantIds).stream()
                .collect(Collectors.toMap(Merchant::getId, Merchant::getDisplayName, (a, b) -> a));

        return page.map(product -> PosProductResponse.from(
                product,
                merchantNamesById.getOrDefault(product.getMerchantId(), "")
        ));
    }

    private String normalizeSearchSku(String rawSku) {
        if (rawSku == null || rawSku.isBlank()) {
            return null;
        }
        return rawSku.trim().toUpperCase(Locale.ROOT).replaceAll("\\s+", "-");
    }
}
