package com.miliuna.api.catalog.api;

import com.miliuna.api.catalog.api.dto.PublicCategoryResponse;
import com.miliuna.api.catalog.api.dto.PublicMerchantResponse;
import com.miliuna.api.catalog.api.dto.PublicProductResponse;
import com.miliuna.api.catalog.service.PublicCatalogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/public/catalog")
@Tag(name = "Public Catalog", description = "Catálogo público de productos, categorías y emprendedores activos")
public class PublicCatalogController {

    private final PublicCatalogService publicCatalogService;

    public PublicCatalogController(PublicCatalogService publicCatalogService) {
        this.publicCatalogService = publicCatalogService;
    }

    @GetMapping("/products")
    @Operation(summary = "Listar productos activos del catálogo público con filtros combinables")
    public ResponseEntity<Page<PublicProductResponse>> listProducts(
            HttpServletRequest request,
            @RequestParam(required = false) List<UUID> merchantIds,
            @RequestParam(required = false) UUID categoryId,
            @RequestParam(required = false) String categorySlug,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "false") boolean onlyInStock,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return ResponseEntity.ok(
                publicCatalogService.listPublicProducts(
                        request,
                        merchantIds,
                        categoryId,
                        categorySlug,
                        q,
                        onlyInStock,
                        pageable
                )
        );
    }

    @GetMapping("/products/{productId}")
    @Operation(summary = "Consultar detalle público de un producto del catálogo")
    public ResponseEntity<PublicProductResponse> getProduct(
            HttpServletRequest request,
            @PathVariable UUID productId
    ) {
        return ResponseEntity.ok(publicCatalogService.getPublicProduct(request, productId));
    }

    @GetMapping("/categories")
    @Operation(summary = "Listar categorías activas de la tienda ordenadas alfabéticamente")
    public ResponseEntity<List<PublicCategoryResponse>> listCategories(HttpServletRequest request) {
        return ResponseEntity.ok(publicCatalogService.listPublicCategories(request));
    }

    @GetMapping("/merchants")
    @Operation(summary = "Listar emprendedores activos en la tienda ordenados alfabéticamente por nombre de marca")
    public ResponseEntity<List<PublicMerchantResponse>> listMerchants(HttpServletRequest request) {
        return ResponseEntity.ok(publicCatalogService.listPublicMerchants(request));
    }
}
