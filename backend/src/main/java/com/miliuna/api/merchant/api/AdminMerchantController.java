package com.miliuna.api.merchant.api;

import com.miliuna.api.merchant.api.dto.AdminMerchantResponse;
import com.miliuna.api.merchant.api.dto.CreateMerchantRequest;
import com.miliuna.api.merchant.api.dto.UpdateMerchantRequest;
import com.miliuna.api.merchant.service.AdminMerchantService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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
@RequestMapping("/api/v1/admin/merchants")
@Tag(name = "Admin Merchants", description = "Gestión administrativa de emprendedores de la tienda")
public class AdminMerchantController {

    private final AdminMerchantService adminMerchantService;

    public AdminMerchantController(AdminMerchantService adminMerchantService) {
        this.adminMerchantService = adminMerchantService;
    }

    @PostMapping
    @Operation(summary = "Crear un nuevo emprendedor vinculado a la tienda del administrador")
    public ResponseEntity<AdminMerchantResponse> createMerchant(
            @Valid @RequestBody CreateMerchantRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(adminMerchantService.createMerchant(request));
    }

    @GetMapping
    @Operation(summary = "Listar todos los emprendedores vinculados a la tienda del administrador")
    public ResponseEntity<List<AdminMerchantResponse>> listMerchants() {
        return ResponseEntity.ok(adminMerchantService.listMerchants());
    }

    @GetMapping("/{merchantId}")
    @Operation(summary = "Consultar detalle de un emprendedor de la tienda")
    public ResponseEntity<AdminMerchantResponse> getMerchant(@PathVariable UUID merchantId) {
        return ResponseEntity.ok(adminMerchantService.getMerchant(merchantId));
    }

    @PatchMapping("/{merchantId}")
    @Operation(summary = "Editar o desactivar un emprendedor en la tienda")
    public ResponseEntity<AdminMerchantResponse> updateMerchant(
            @PathVariable UUID merchantId,
            @Valid @RequestBody UpdateMerchantRequest request
    ) {
        return ResponseEntity.ok(adminMerchantService.updateMerchant(merchantId, request));
    }
}
