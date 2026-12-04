package com.miliuna.api.store.api;

import com.miliuna.api.store.api.dto.StoreStatusResponse;
import com.miliuna.api.store.api.dto.UpdateOperationalModeRequest;
import com.miliuna.api.store.service.StoreService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/store")
@Tag(name = "Admin Store", description = "Endpoints administrativos de control de tienda")
public class AdminStoreController {

    private final StoreService storeService;

    public AdminStoreController(StoreService storeService) {
        this.storeService = storeService;
    }

    @PatchMapping("/operational-mode")
    @Operation(summary = "Alternar el modo operativo de la tienda (ONLINE_OPEN / POS_OPEN_WEB_PAUSED)")
    public ResponseEntity<StoreStatusResponse> updateOperationalMode(
            @Valid @RequestBody UpdateOperationalModeRequest request
    ) {
        return ResponseEntity.ok(storeService.updateOperationalMode(request.operationalMode()));
    }
}
