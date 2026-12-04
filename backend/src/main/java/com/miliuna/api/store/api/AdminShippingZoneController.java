package com.miliuna.api.store.api;

import com.miliuna.api.store.api.dto.AdminShippingZoneResponse;
import com.miliuna.api.store.api.dto.CreateShippingZoneRequest;
import com.miliuna.api.store.api.dto.UpdateShippingZoneRequest;
import com.miliuna.api.store.service.ShippingZoneService;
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
@RequestMapping("/api/v1/admin/shipping-zones")
public class AdminShippingZoneController {

    private final ShippingZoneService shippingZoneService;

    public AdminShippingZoneController(ShippingZoneService shippingZoneService) {
        this.shippingZoneService = shippingZoneService;
    }

    @PostMapping
    public ResponseEntity<AdminShippingZoneResponse> createZone(@Valid @RequestBody CreateShippingZoneRequest request) {
        AdminShippingZoneResponse created = shippingZoneService.createZone(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping
    public ResponseEntity<List<AdminShippingZoneResponse>> listZones() {
        return ResponseEntity.ok(shippingZoneService.listAdminZones());
    }

    @PatchMapping("/{id}")
    public ResponseEntity<AdminShippingZoneResponse> updateZone(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateShippingZoneRequest request
    ) {
        return ResponseEntity.ok(shippingZoneService.updateZone(id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deactivateZone(@PathVariable UUID id) {
        shippingZoneService.deactivateZone(id);
        return ResponseEntity.noContent().build();
    }
}
