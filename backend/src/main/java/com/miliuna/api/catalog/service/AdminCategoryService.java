package com.miliuna.api.catalog.service;

import com.miliuna.api.catalog.api.dto.AdminCategoryResponse;
import com.miliuna.api.catalog.api.dto.CreateCategoryRequest;
import com.miliuna.api.catalog.api.dto.UpdateCategoryRequest;
import com.miliuna.api.catalog.domain.Category;
import com.miliuna.api.catalog.domain.CategoryRepository;
import com.miliuna.api.common.context.StoreContextResolver;
import com.miliuna.api.common.exception.BusinessConflictException;
import com.miliuna.api.common.exception.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class AdminCategoryService {

    private final CategoryRepository categoryRepository;
    private final StoreContextResolver storeContextResolver;

    public AdminCategoryService(
            CategoryRepository categoryRepository,
            StoreContextResolver storeContextResolver
    ) {
        this.categoryRepository = categoryRepository;
        this.storeContextResolver = storeContextResolver;
    }

    @Transactional
    public AdminCategoryResponse createCategory(CreateCategoryRequest request) {
        UUID storeId = storeContextResolver.resolveAdminStoreId();
        String trimmedName = request.name().trim();
        String sourceForSlug = (request.slug() != null && !request.slug().isBlank())
                ? request.slug()
                : trimmedName;
        String normalizedSlug = slugify(sourceForSlug);

        if (categoryRepository.existsByStoreIdAndSlugIgnoreCase(storeId, normalizedSlug)) {
            throw new BusinessConflictException(
                    "Ya existe una categoría con el identificador (slug) '" + normalizedSlug + "' en esta tienda."
            );
        }

        Category category = new Category();
        category.setStoreId(storeId);
        category.setName(trimmedName);
        category.setSlug(normalizedSlug);
        category.setActive(request.isActive() == null || request.isActive());

        return AdminCategoryResponse.from(categoryRepository.save(category));
    }

    @Transactional(readOnly = true)
    public List<AdminCategoryResponse> listCategories() {
        UUID storeId = storeContextResolver.resolveAdminStoreId();
        return categoryRepository.findByStoreIdOrderByNameAsc(storeId).stream()
                .map(AdminCategoryResponse::from)
                .toList();
    }

    @Transactional
    public AdminCategoryResponse updateCategory(UUID categoryId, UpdateCategoryRequest request) {
        UUID storeId = storeContextResolver.resolveAdminStoreId();
        Category category = categoryRepository.findByIdAndStoreId(categoryId, storeId)
                .orElseThrow(() -> new ResourceNotFoundException("Categoría no encontrada en la tienda."));

        if (request.name() != null) {
            String trimmedName = request.name().trim();
            if (trimmedName.isEmpty()) {
                throw new IllegalArgumentException("El nombre de la categoría no puede estar vacío");
            }
            category.setName(trimmedName);

            // Si no envió un slug explícito pero cambió el nombre, re-generar slug a partir del nombre
            if (request.slug() == null) {
                String newSlug = slugify(trimmedName);
                if (categoryRepository.existsByStoreIdAndSlugIgnoreCaseAndIdNot(storeId, newSlug, categoryId)) {
                    throw new BusinessConflictException(
                            "Ya existe una categoría con el identificador (slug) '" + newSlug + "' en esta tienda."
                    );
                }
                category.setSlug(newSlug);
            }
        }

        if (request.slug() != null) {
            String newSlug = slugify(request.slug());
            if (categoryRepository.existsByStoreIdAndSlugIgnoreCaseAndIdNot(storeId, newSlug, categoryId)) {
                throw new BusinessConflictException(
                        "Ya existe una categoría con el identificador (slug) '" + newSlug + "' en esta tienda."
                );
            }
            category.setSlug(newSlug);
        }

        if (request.isActive() != null) {
            category.setActive(request.isActive());
        }

        return AdminCategoryResponse.from(categoryRepository.save(category));
    }

    @Transactional
    public AdminCategoryResponse deactivateCategory(UUID categoryId) {
        UUID storeId = storeContextResolver.resolveAdminStoreId();
        Category category = categoryRepository.findByIdAndStoreId(categoryId, storeId)
                .orElseThrow(() -> new ResourceNotFoundException("Categoría no encontrada en la tienda."));
        category.setActive(false);
        return AdminCategoryResponse.from(categoryRepository.save(category));
    }

    public static String slugify(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("El nombre o slug de la categoría es inválido");
        }
        String decomposed = Normalizer.normalize(raw.trim(), Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        String slug = decomposed
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        if (slug.isEmpty()) {
            throw new IllegalArgumentException("El nombre o slug de la categoría no contiene caracteres alfanuméricos válidos");
        }
        return slug.length() > 120 ? slug.substring(0, 120).replaceAll("-+$", "") : slug;
    }
}
