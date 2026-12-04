package com.miliuna.api.store.api;

import com.miliuna.api.store.api.dto.ShippingEstimateResponse;
import com.miliuna.api.store.service.ShippingZoneService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/public/shipping")
public class PublicShippingController {

    private final ShippingZoneService shippingZoneService;

    public PublicShippingController(ShippingZoneService shippingZoneService) {
        this.shippingZoneService = shippingZoneService;
    }

    @GetMapping("/estimate")
    public ResponseEntity<ShippingEstimateResponse> estimateShipping(
            @RequestParam(name = "zipCode", required = false) String zipCode,
            HttpServletRequest request
    ) {
        return ResponseEntity.ok(shippingZoneService.estimatePublicShipping(request, zipCode));
    }
}
