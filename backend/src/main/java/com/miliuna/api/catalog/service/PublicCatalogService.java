package com.miliuna.api.catalog.service;

import com.miliuna.api.catalog.api.dto.PublicCategoryResponse;
import com.miliuna.api.catalog.api.dto.PublicMerchantResponse;
import com.miliuna.api.catalog.api.dto.PublicProductResponse;
import com.miliuna.api.catalog.domain.Category;
import com.miliuna.api.catalog.domain.CategoryRepository;
import com.miliuna.api.catalog.domain.ChannelVisibility;
import com.miliuna.api.catalog.domain.Product;
import com.miliuna.api.catalog.domain.ProductRepository;
import com.miliuna.api.catalog.domain.ProductSpecifications;
import com.miliuna.api.common.context.StoreContextResolver;
import com.miliuna.api.common.exception.ResourceNotFoundException;
import com.miliuna.api.merchant.domain.Merchant;
import com.miliuna.api.merchant.domain.MerchantRepository;
import com.miliuna.api.merchant.domain.StoreMerchant;
import com.miliuna.api.merchant.domain.StoreMerchantRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class PublicCatalogService {

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final MerchantRepository merchantRepository;
    private final StoreMerchantRepository storeMerchantRepository;
    private final StoreContextResolver storeContextResolver;

    public PublicCatalogService(
            ProductRepository productRepository,
            CategoryRepository categoryRepository,
            MerchantRepository merchantRepository,
            StoreMerchantRepository storeMerchantRepository,
            StoreContextResolver storeContextResolver
    ) {
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
        this.merchantRepository = merchantRepository;
        this.storeMerchantRepository = storeMerchantRepository;
        this.storeContextResolver = storeContextResolver;
    }

    @Transactional(readOnly = true)
    public Page<PublicProductResponse> listPublicProducts(
            HttpServletRequest request,
            List<UUID> merchantIds,
            UUID categoryId,
            String categorySlug,
            String q,
            boolean onlyInStock,
            Pageable pageable
    ) {
        UUID storeId = storeContextResolver.resolvePublicStoreId(request);
        Pageable normalizedPageable = normalizePublicSort(pageable);

        List<StoreMerchant> activeStoreMerchants = storeMerchantRepository.findByStoreIdAndActiveTrue(storeId);
        if (activeStoreMerchants.isEmpty()) {
            return Page.empty(normalizedPageable);
        }

        Map<UUID, StoreMerchant> activeStoreMerchantsById = activeStoreMerchants.stream()
                .collect(Collectors.toMap(StoreMerchant::getMerchantId, Function.identity(), (a, b) -> a));

        Set<UUID> allowedMerchantIds;
        if (merchantIds != null && !merchantIds.isEmpty()) {
            allowedMerchantIds = merchantIds.stream()
                    .filter(Objects::nonNull)
                    .filter(activeStoreMerchantsById::containsKey)
                    .collect(Collectors.toSet());
            if (allowedMerchantIds.isEmpty()) {
                return Page.empty(normalizedPageable);
            }
        } else {
            allowedMerchantIds = activeStoreMerchantsById.keySet();
        }

        UUID resolvedCategoryId = null;
        if (categoryId != null) {
            Category cat = categoryRepository.findByIdAndStoreId(categoryId, storeId)
                    .filter(Category::isActive)
                    .orElse(null);
            if (cat == null) {
                return Page.empty(normalizedPageable);
            }
            resolvedCategoryId = cat.getId();
        }
        if (categorySlug != null && !categorySlug.isBlank()) {
            Category catBySlug = categoryRepository.findByStoreIdAndSlugIgnoreCase(storeId, categorySlug.trim())
                    .filter(Category::isActive)
                    .orElse(null);
            if (catBySlug == null || (resolvedCategoryId != null && !resolvedCategoryId.equals(catBySlug.getId()))) {
                return Page.empty(normalizedPageable);
            }
            resolvedCategoryId = catBySlug.getId();
        }

        Page<Product> productPage = productRepository.findAll(
                ProductSpecifications.forPublicCatalog(storeId, allowedMerchantIds, resolvedCategoryId, q, onlyInStock),
                normalizedPageable
        );

        if (productPage.isEmpty()) {
            return new PageImpl<>(List.of(), normalizedPageable, productPage.getTotalElements());
        }

        Set<UUID> pageMerchantIds = productPage.getContent().stream()
                .map(Product::getMerchantId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        Map<UUID, String> merchantNames = merchantRepository.findAllById(pageMerchantIds).stream()
                .collect(Collectors.toMap(Merchant::getId, Merchant::getDisplayName));

        Set<UUID> pageCategoryIds = productPage.getContent().stream()
                .map(Product::getCategoryId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        Map<UUID, Category> categoriesById = pageCategoryIds.isEmpty()
                ? Map.of()
                : categoryRepository.findAllById(pageCategoryIds).stream()
                        .filter(Category::isActive)
                        .collect(Collectors.toMap(Category::getId, Function.identity()));

        return productPage.map(p -> {
            StoreMerchant sm = activeStoreMerchantsById.get(p.getMerchantId());
            Category cat = p.getCategoryId() != null ? categoriesById.get(p.getCategoryId()) : null;
            return PublicProductResponse.from(
                    p,
                    merchantNames.get(p.getMerchantId()),
                    sm != null ? sm.getSkuPrefix() : null,
                    cat
            );
        });
    }

    @Transactional(readOnly = true)
    public PublicProductResponse getPublicProduct(HttpServletRequest request, UUID productId) {
        UUID storeId = storeContextResolver.resolvePublicStoreId(request);

        Product product = productRepository.findByIdAndStoreId(productId, storeId)
                .filter(Product::isActive)
                .filter(p -> p.getChannelVisibility() == ChannelVisibility.BOTH
                        || p.getChannelVisibility() == ChannelVisibility.WEB_ONLY)
                .orElseThrow(() -> new ResourceNotFoundException("Producto no encontrado en el catálogo."));

        StoreMerchant storeMerchant = storeMerchantRepository.findByStoreIdAndMerchantId(storeId, product.getMerchantId())
                .filter(StoreMerchant::isActive)
                .orElseThrow(() -> new ResourceNotFoundException("Producto no encontrado en el catálogo."));

        Merchant merchant = merchantRepository.findById(product.getMerchantId())
                .orElseThrow(() -> new ResourceNotFoundException("Producto no encontrado en el catálogo."));

        Category category = product.getCategoryId() != null
                ? categoryRepository.findByIdAndStoreId(product.getCategoryId(), storeId)
                        .filter(Category::isActive)
                        .orElse(null)
                : null;

        return PublicProductResponse.from(
                product,
                merchant.getDisplayName(),
                storeMerchant.getSkuPrefix(),
                category
        );
    }

    @Transactional(readOnly = true)
    public List<PublicCategoryResponse> listPublicCategories(HttpServletRequest request) {
        UUID storeId = storeContextResolver.resolvePublicStoreId(request);
        return categoryRepository.findByStoreIdAndActiveTrueOrderByNameAsc(storeId).stream()
                .map(PublicCategoryResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PublicMerchantResponse> listPublicMerchants(HttpServletRequest request) {
        UUID storeId = storeContextResolver.resolvePublicStoreId(request);
        List<StoreMerchant> activeStoreMerchants = storeMerchantRepository.findByStoreIdAndActiveTrue(storeId);
        if (activeStoreMerchants.isEmpty()) {
            return List.of();
        }

        Set<UUID> merchantIds = activeStoreMerchants.stream()
                .map(StoreMerchant::getMerchantId)
                .collect(Collectors.toSet());

        Map<UUID, Merchant> merchantsById = merchantRepository.findAllById(merchantIds).stream()
                .collect(Collectors.toMap(Merchant::getId, Function.identity()));

        return activeStoreMerchants.stream()
                .filter(sm -> merchantsById.containsKey(sm.getMerchantId()))
                .map(sm -> {
                    Merchant merchant = merchantsById.get(sm.getMerchantId());
                    return new PublicMerchantResponse(
                            sm.getMerchantId(),
                            merchant.getDisplayName(),
                            sm.getSkuPrefix(),
                            merchant.getPublicBio(),
                            merchant.getCoverImageUrl(),
                            merchant.getLocation(),
                            merchant.getInstagramHandle()
                    );
                })
                .sorted(Comparator.comparing(
                        m -> m.brandName() != null ? m.brandName().toLowerCase(Locale.ROOT) : ""
                ))
                .toList();
    }

    private Pageable normalizePublicSort(Pageable pageable) {
        if (pageable == null) {
            return PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "createdAt"));
        }
        if (pageable.getSort().isUnsorted()) {
            return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                    Sort.by(Sort.Direction.DESC, "createdAt"));
        }

        List<Sort.Order> mappedOrders = new ArrayList<>();
        for (Sort.Order order : pageable.getSort()) {
            String prop = order.getProperty();
            if ("price".equalsIgnoreCase(prop) || "unitPrice".equalsIgnoreCase(prop)) {
                mappedOrders.add(new Sort.Order(order.getDirection(), "unitPrice"));
            } else if ("createdAt".equalsIgnoreCase(prop)) {
                mappedOrders.add(new Sort.Order(order.getDirection(), "createdAt"));
            } else if ("name".equalsIgnoreCase(prop)) {
                mappedOrders.add(new Sort.Order(order.getDirection(), "name"));
            } else {
                mappedOrders.add(new Sort.Order(Sort.Direction.DESC, "createdAt"));
            }
        }
        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by(mappedOrders));
    }
}
