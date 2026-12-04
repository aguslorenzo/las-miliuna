package com.miliuna.api.catalog.api;

import com.miliuna.api.catalog.api.dto.AdminCategoryResponse;
import com.miliuna.api.catalog.api.dto.CreateCategoryRequest;
import com.miliuna.api.catalog.api.dto.UpdateCategoryRequest;
import com.miliuna.api.catalog.service.AdminCategoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/categories")
@Tag(name = "Admin Categories", description = "Gestión administrativa de categorías de productos por tienda")
public class AdminCategoryController {

    private final AdminCategoryService adminCategoryService;

    public AdminCategoryController(AdminCategoryService adminCategoryService) {
        this.adminCategoryService = adminCategoryService;
    }

    @PostMapping
    @Operation(summary = "Crear una nueva categoría en la tienda del administrador")
    public ResponseEntity<AdminCategoryResponse> createCategory(
            @Valid @RequestBody CreateCategoryRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(adminCategoryService.createCategory(request));
    }

    @GetMapping
    @Operation(summary = "Listar todas las categorías de la tienda del administrador")
    public ResponseEntity<List<AdminCategoryResponse>> listCategories() {
        return ResponseEntity.ok(adminCategoryService.listCategories());
    }

    @PatchMapping("/{categoryId}")
    @Operation(summary = "Actualizar o cambiar estado de una categoría de la tienda")
    public ResponseEntity<AdminCategoryResponse> updateCategory(
            @PathVariable UUID categoryId,
            @Valid @RequestBody UpdateCategoryRequest request
    ) {
        return ResponseEntity.ok(adminCategoryService.updateCategory(categoryId, request));
    }

    @DeleteMapping("/{categoryId}")
    @Operation(summary = "Desactivar lógicamente una categoría de la tienda")
    public ResponseEntity<AdminCategoryResponse> deactivateCategory(@PathVariable UUID categoryId) {
        return ResponseEntity.ok(adminCategoryService.deactivateCategory(categoryId));
    }
}
