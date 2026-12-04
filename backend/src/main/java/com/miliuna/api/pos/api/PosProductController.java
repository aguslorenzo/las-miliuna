package com.miliuna.api.pos.api;

import com.miliuna.api.pos.api.dto.PosProductResponse;
import com.miliuna.api.pos.service.PosProductQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/pos/products")
@Tag(name = "Admin POS", description = "Operación diaria de caja presencial (POS) y reservas de IG Live")
public class PosProductController {

    private final PosProductQueryService posProductQueryService;

    public PosProductController(PosProductQueryService posProductQueryService) {
        this.posProductQueryService = posProductQueryService;
    }

    @GetMapping
    @Operation(summary = "Búsqueda rápida de productos activos vendibles en caja POS (BOTH / POS_ONLY)")
    public ResponseEntity<Page<PosProductResponse>> searchProducts(
            @RequestParam(required = false) String sku,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) UUID merchantId,
            @PageableDefault(size = 20, sort = "name", direction = Sort.Direction.ASC) Pageable pageable
    ) {
        return ResponseEntity.ok(posProductQueryService.searchProducts(sku, q, merchantId, pageable));
    }
}
