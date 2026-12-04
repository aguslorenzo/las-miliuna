package com.miliuna.api.order.api;

import com.miliuna.api.common.guard.RequireOnlineStoreOpen;
import com.miliuna.api.order.api.dto.CheckoutRequest;
import com.miliuna.api.order.api.dto.CheckoutResponse;
import com.miliuna.api.order.service.PublicCheckoutService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/public/checkout")
@RequireOnlineStoreOpen
public class PublicCheckoutController {

    private final PublicCheckoutService publicCheckoutService;

    public PublicCheckoutController(PublicCheckoutService publicCheckoutService) {
        this.publicCheckoutService = publicCheckoutService;
    }

    @PostMapping
    public ResponseEntity<CheckoutResponse> checkout(
            @Valid @RequestBody CheckoutRequest request,
            HttpServletRequest httpRequest
    ) {
        CheckoutResponse response = publicCheckoutService.checkout(httpRequest, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }
}
