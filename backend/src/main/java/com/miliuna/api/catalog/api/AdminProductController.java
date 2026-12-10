package com.miliuna.api.catalog.api;

import com.miliuna.api.catalog.api.dto.AdminProductResponse;
import com.miliuna.api.catalog.api.dto.BatchUpdateProductsRequest;
import com.miliuna.api.catalog.api.dto.CreateProductRequest;
import com.miliuna.api.catalog.api.dto.UpdateProductRequest;
import com.miliuna.api.catalog.domain.ImageStatus;
import com.miliuna.api.catalog.domain.StockSemaphore;
import com.miliuna.api.catalog.service.AdminProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/products")
@Tag(name = "Admin Products", description = "Gestión administrativa de productos e inventario por tienda")
public class AdminProductController {

    private final AdminProductService adminProductService;

    public AdminProductController(AdminProductService adminProductService) {
        this.adminProductService = adminProductService;
    }

    @PostMapping
    @Operation(summary = "Crear un nuevo producto con normalización idempotente de SKU")
    public ResponseEntity<AdminProductResponse> createProduct(
            @Valid @RequestBody CreateProductRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(adminProductService.createProduct(request));
    }

    @GetMapping
    @Operation(summary = "Listar productos paginados y filtrables con cálculo de semáforo de stock")
    public ResponseEntity<Page<AdminProductResponse>> listProducts(
            @RequestParam(required = false) UUID merchantId,
            @RequestParam(required = false) UUID categoryId,
            @RequestParam(required = false) Boolean isActive,
            @RequestParam(required = false) StockSemaphore stockSemaphore,
            @RequestParam(required = false) ImageStatus imageStatus,
            @RequestParam(required = false) String q,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        return ResponseEntity.ok(adminProductService.listProducts(
                merchantId,
                categoryId,
                isActive,
                stockSemaphore,
                imageStatus,
                q,
                pageable
        ));
    }

    @GetMapping("/{productId}")
    @Operation(summary = "Consultar detalle de un producto de la tienda")
    public ResponseEntity<AdminProductResponse> getProduct(@PathVariable UUID productId) {
        return ResponseEntity.ok(adminProductService.getProduct(productId));
    }

    @PatchMapping("/batch")
    @Operation(summary = "Actualizar múltiples productos en lote con control de concurrencia optimista (@Version)")
    public ResponseEntity<List<AdminProductResponse>> batchUpdateProducts(
            @Valid @RequestBody BatchUpdateProductsRequest request
    ) {
        return ResponseEntity.ok(adminProductService.batchUpdateProducts(request));
    }

    @PatchMapping("/{productId}")
    @Operation(summary = "Actualizar parcialmente un producto de la tienda")
    public ResponseEntity<AdminProductResponse> updateProduct(
            @PathVariable UUID productId,
            @Valid @RequestBody UpdateProductRequest request
    ) {
        return ResponseEntity.ok(adminProductService.updateProduct(productId, request));
    }

    @DeleteMapping("/{productId}")
    @Operation(summary = "Dar de baja lógica un producto de la tienda (is_active = false)")
    public ResponseEntity<AdminProductResponse> deactivateProduct(@PathVariable UUID productId) {
        return ResponseEntity.ok(adminProductService.deactivateProduct(productId));
    }
}
