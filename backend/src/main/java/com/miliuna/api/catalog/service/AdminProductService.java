package com.miliuna.api.catalog.service;

import com.miliuna.api.catalog.api.dto.AdminProductResponse;
import com.miliuna.api.catalog.api.dto.BatchUpdateProductsRequest;
import com.miliuna.api.catalog.api.dto.CreateProductRequest;
import com.miliuna.api.catalog.api.dto.UpdateProductRequest;
import com.miliuna.api.catalog.csv.SkuNormalizer;
import com.miliuna.api.catalog.domain.Category;
import com.miliuna.api.catalog.domain.CategoryRepository;
import com.miliuna.api.catalog.domain.ChannelVisibility;
import com.miliuna.api.catalog.domain.ImageStatus;
import com.miliuna.api.catalog.domain.Product;
import com.miliuna.api.catalog.domain.ProductRepository;
import com.miliuna.api.catalog.domain.ProductSpecifications;
import com.miliuna.api.catalog.domain.StockSemaphore;
import com.miliuna.api.common.context.StoreContextResolver;
import com.miliuna.api.common.exception.BusinessConflictException;
import com.miliuna.api.common.exception.ResourceNotFoundException;
import com.miliuna.api.merchant.domain.Merchant;
import com.miliuna.api.merchant.domain.MerchantRepository;
import com.miliuna.api.merchant.domain.StoreMerchant;
import com.miliuna.api.merchant.domain.StoreMerchantRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class AdminProductService {

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final MerchantRepository merchantRepository;
    private final StoreMerchantRepository storeMerchantRepository;
    private final StoreContextResolver storeContextResolver;

    public AdminProductService(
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

    @Transactional
    public AdminProductResponse createProduct(CreateProductRequest request) {
        UUID storeId = storeContextResolver.resolveAdminStoreId();

        StoreMerchant storeMerchant = storeMerchantRepository.findByStoreIdAndMerchantId(storeId, request.merchantId())
                .orElseThrow(() -> new ResourceNotFoundException("El emprendedor indicado no pertenece a la tienda."));
        Merchant merchant = merchantRepository.findById(request.merchantId())
                .orElseThrow(() -> new ResourceNotFoundException("Emprendedor no encontrado."));

        Category category = null;
        if (request.categoryId() != null) {
            category = categoryRepository.findByIdAndStoreId(request.categoryId(), storeId)
                    .orElseThrow(() -> new ResourceNotFoundException("La categoría indicada no pertenece a la tienda."));
        }

        String normalizedSku = SkuNormalizer.normalizeProductSku(storeMerchant.getSkuPrefix(), request.sku());
        if (productRepository.findByStoreIdAndSkuIgnoreCase(storeId, normalizedSku).isPresent()) {
            throw new BusinessConflictException(
                    "Ya existe un producto con el SKU '" + normalizedSku + "' en esta tienda."
            );
        }

        int stockAvailable = request.stockAvailable() != null ? request.stockAvailable() : 0;
        int initialQuantity = request.initialQuantity() != null ? request.initialQuantity() : stockAvailable;
        int lowStockThreshold = request.lowStockThreshold() != null ? request.lowStockThreshold() : 2;
        String cleanedImageUrl = trimToNull(request.imageUrl());

        ImageStatus imageStatus;
        if (request.imageStatus() != null) {
            imageStatus = request.imageStatus();
        } else if (cleanedImageUrl != null) {
            imageStatus = ImageStatus.PENDING_APPROVAL;
        } else {
            imageStatus = ImageStatus.NONE;
        }

        Product product = new Product();
        product.setStoreId(storeId);
        product.setMerchantId(request.merchantId());
        product.setCategoryId(request.categoryId());
        product.setSku(normalizedSku);
        product.setName(request.name().trim());
        product.setDescription(trimToNull(request.description()));
        product.setUnitPrice(request.unitPrice());
        product.setStockAvailable(stockAvailable);
        product.setInitialQuantity(initialQuantity);
        product.setLowStockThreshold(lowStockThreshold);
        product.setChannelVisibility(
                request.channelVisibility() != null ? request.channelVisibility() : ChannelVisibility.BOTH
        );
        product.setImageUrl(cleanedImageUrl);
        product.setImageStatus(imageStatus);
        product.setActive(request.isActive() == null || request.isActive());

        Product saved = productRepository.saveAndFlush(product);
        return AdminProductResponse.from(
                saved,
                merchant.getDisplayName(),
                storeMerchant.getSkuPrefix(),
                category != null ? category.getName() : null
        );
    }

    @Transactional(readOnly = true)
    public Page<AdminProductResponse> listProducts(
            UUID merchantId,
            UUID categoryId,
            Boolean isActive,
            StockSemaphore stockSemaphore,
            ImageStatus imageStatus,
            String q,
            Pageable pageable
    ) {
        UUID storeId = storeContextResolver.resolveAdminStoreId();
        Page<Product> page = productRepository.findAll(
                ProductSpecifications.forAdminFilter(
                        storeId,
                        merchantId,
                        categoryId,
                        isActive,
                        stockSemaphore,
                        imageStatus,
                        q
                ),
                pageable
        );

        Map<UUID, String> merchantNames = loadMerchantNames(page.getContent());
        Map<UUID, String> merchantPrefixes = loadMerchantPrefixes(storeId);
        Map<UUID, String> categoryNames = loadCategoryNames(page.getContent());

        return page.map(p -> AdminProductResponse.from(
                p,
                merchantNames.get(p.getMerchantId()),
                merchantPrefixes.get(p.getMerchantId()),
                p.getCategoryId() != null ? categoryNames.get(p.getCategoryId()) : null
        ));
    }

    @Transactional(readOnly = true)
    public AdminProductResponse getProduct(UUID productId) {
        UUID storeId = storeContextResolver.resolveAdminStoreId();
        Product product = productRepository.findByIdAndStoreId(productId, storeId)
                .orElseThrow(() -> new ResourceNotFoundException("Producto no encontrado en la tienda."));
        return toSingleResponse(storeId, product);
    }

    @Transactional
    public AdminProductResponse updateProduct(UUID productId, UpdateProductRequest request) {
        UUID storeId = storeContextResolver.resolveAdminStoreId();
        Product product = productRepository.findByIdAndStoreId(productId, storeId)
                .orElseThrow(() -> new ResourceNotFoundException("Producto no encontrado en la tienda."));
        StoreMerchant storeMerchant = storeMerchantRepository.findByStoreIdAndMerchantId(storeId, product.getMerchantId())
                .orElseThrow(() -> new ResourceNotFoundException("El emprendedor del producto no pertenece a la tienda."));

        if (request.categoryId() != null) {
            categoryRepository.findByIdAndStoreId(request.categoryId(), storeId)
                    .orElseThrow(() -> new ResourceNotFoundException("La categoría indicada no pertenece a la tienda."));
            product.setCategoryId(request.categoryId());
        }

        if (request.sku() != null) {
            String normalizedSku = SkuNormalizer.normalizeProductSku(storeMerchant.getSkuPrefix(), request.sku());
            productRepository.findByStoreIdAndSkuIgnoreCase(storeId, normalizedSku)
                    .filter(existing -> !existing.getId().equals(productId))
                    .ifPresent(existing -> {
                        throw new BusinessConflictException(
                                "Ya existe otro producto con el SKU '" + normalizedSku + "' en esta tienda."
                        );
                    });
            product.setSku(normalizedSku);
        }

        if (request.name() != null) {
            String trimmedName = request.name().trim();
            if (trimmedName.isEmpty()) {
                throw new IllegalArgumentException("El nombre del producto no puede estar vacío");
            }
            product.setName(trimmedName);
        }

        if (request.description() != null) {
            product.setDescription(trimToNull(request.description()));
        }

        if (request.unitPrice() != null) {
            product.setUnitPrice(request.unitPrice());
        }

        if (request.stockAvailable() != null) {
            product.setStockAvailable(request.stockAvailable());
        }

        if (request.initialQuantity() != null) {
            product.setInitialQuantity(request.initialQuantity());
        }

        if (request.lowStockThreshold() != null) {
            product.setLowStockThreshold(request.lowStockThreshold());
        }

        if (request.channelVisibility() != null) {
            product.setChannelVisibility(request.channelVisibility());
        }

        if (request.imageUrl() != null) {
            String cleanedUrl = trimToNull(request.imageUrl());
            product.setImageUrl(cleanedUrl);
            if (request.imageStatus() == null) {
                product.setImageStatus(cleanedUrl != null ? ImageStatus.PENDING_APPROVAL : ImageStatus.NONE);
            }
        }

        if (request.imageStatus() != null) {
            product.setImageStatus(request.imageStatus());
        }

        if (request.isActive() != null) {
            product.setActive(request.isActive());
        }

        Product saved = productRepository.saveAndFlush(product);
        return toSingleResponse(storeId, saved);
    }

    @Transactional
    public AdminProductResponse deactivateProduct(UUID productId) {
        UUID storeId = storeContextResolver.resolveAdminStoreId();
        Product product = productRepository.findByIdAndStoreId(productId, storeId)
                .orElseThrow(() -> new ResourceNotFoundException("Producto no encontrado en la tienda."));
        product.setActive(false);
        Product saved = productRepository.saveAndFlush(product);
        return toSingleResponse(storeId, saved);
    }

    @Transactional
    public List<AdminProductResponse> batchUpdateProducts(BatchUpdateProductsRequest request) {
        UUID storeId = storeContextResolver.resolveAdminStoreId();
        List<Product> updatedProducts = new ArrayList<>();

        for (BatchUpdateProductsRequest.BatchProductItem item : request.items()) {
            Product product = productRepository.findByIdAndStoreId(item.id(), storeId)
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Producto no encontrado en la tienda: " + item.id()
                    ));

            if (!Objects.equals(product.getVersion(), item.version())) {
                throw new ObjectOptimisticLockingFailureException(Product.class, product.getId());
            }

            if (item.categoryId() != null) {
                categoryRepository.findByIdAndStoreId(item.categoryId(), storeId)
                        .orElseThrow(() -> new ResourceNotFoundException(
                                "La categoría indicada no pertenece a la tienda: " + item.categoryId()
                        ));
                product.setCategoryId(item.categoryId());
            }

            if (item.name() != null) {
                String trimmedName = item.name().trim();
                if (trimmedName.isEmpty()) {
                    throw new IllegalArgumentException("El nombre del producto no puede estar vacío");
                }
                product.setName(trimmedName);
            }

            if (item.unitPrice() != null) {
                product.setUnitPrice(item.unitPrice());
            }

            if (item.stockAvailable() != null) {
                product.setStockAvailable(item.stockAvailable());
            }

            if (item.lowStockThreshold() != null) {
                product.setLowStockThreshold(item.lowStockThreshold());
            }

            if (item.channelVisibility() != null) {
                product.setChannelVisibility(item.channelVisibility());
            }

            if (item.imageUrl() != null) {
                String cleanedUrl = trimToNull(item.imageUrl());
                product.setImageUrl(cleanedUrl);
                if (item.imageStatus() == null) {
                    product.setImageStatus(cleanedUrl != null ? ImageStatus.PENDING_APPROVAL : ImageStatus.NONE);
                }
            }

            if (item.imageStatus() != null) {
                product.setImageStatus(item.imageStatus());
            }

            if (item.isActive() != null) {
                product.setActive(item.isActive());
            }

            updatedProducts.add(productRepository.saveAndFlush(product));
        }

        Map<UUID, String> merchantNames = loadMerchantNames(updatedProducts);
        Map<UUID, String> merchantPrefixes = loadMerchantPrefixes(storeId);
        Map<UUID, String> categoryNames = loadCategoryNames(updatedProducts);

        return updatedProducts.stream()
                .map(p -> AdminProductResponse.from(
                        p,
                        merchantNames.get(p.getMerchantId()),
                        merchantPrefixes.get(p.getMerchantId()),
                        p.getCategoryId() != null ? categoryNames.get(p.getCategoryId()) : null
                ))
                .toList();
    }

    private AdminProductResponse toSingleResponse(UUID storeId, Product product) {
        String merchantName = merchantRepository.findById(product.getMerchantId())
                .map(Merchant::getDisplayName)
                .orElse(null);
        String merchantPrefix = storeMerchantRepository.findByStoreIdAndMerchantId(storeId, product.getMerchantId())
                .map(StoreMerchant::getSkuPrefix)
                .orElse(null);
        String categoryName = product.getCategoryId() != null
                ? categoryRepository.findById(product.getCategoryId()).map(Category::getName).orElse(null)
                : null;
        return AdminProductResponse.from(product, merchantName, merchantPrefix, categoryName);
    }

    private Map<UUID, String> loadMerchantNames(Collection<Product> products) {
        Set<UUID> merchantIds = products.stream()
                .map(Product::getMerchantId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (merchantIds.isEmpty()) {
            return Map.of();
        }
        return merchantRepository.findAllById(merchantIds).stream()
                .collect(Collectors.toMap(Merchant::getId, Merchant::getDisplayName));
    }

    private Map<UUID, String> loadMerchantPrefixes(UUID storeId) {
        return storeMerchantRepository.findByStoreIdOrderByCreatedAtDesc(storeId).stream()
                .collect(Collectors.toMap(StoreMerchant::getMerchantId, StoreMerchant::getSkuPrefix, (a, b) -> a));
    }

    private Map<UUID, String> loadCategoryNames(Collection<Product> products) {
        Set<UUID> categoryIds = products.stream()
                .map(Product::getCategoryId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (categoryIds.isEmpty()) {
            return Map.of();
        }
        return categoryRepository.findAllById(categoryIds).stream()
                .collect(Collectors.toMap(Category::getId, Category::getName));
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
