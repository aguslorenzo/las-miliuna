package com.miliuna.api.store.api;

import com.miliuna.api.store.api.dto.StoreStatusResponse;
import com.miliuna.api.store.service.StoreService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/public/store")
@Tag(name = "Public Store", description = "Endpoints públicos de estado y configuración de tienda")
public class PublicStoreController {

    private final StoreService storeService;

    public PublicStoreController(StoreService storeService) {
        this.storeService = storeService;
    }

    @GetMapping("/status")
    @Operation(summary = "Consultar el estado operativo actual de la tienda")
    public ResponseEntity<StoreStatusResponse> getStoreStatus(HttpServletRequest request) {
        return ResponseEntity.ok(storeService.getPublicStoreStatus(request));
    }
}
