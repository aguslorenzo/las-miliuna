package com.miliuna.api.order.api;

import com.miliuna.api.order.api.dto.PublicOrderStatusResponse;
import com.miliuna.api.order.service.MercadoPagoSyncService;
import com.miliuna.api.order.service.PublicOrderQueryService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/public/orders")
public class PublicOrderController {

    private final PublicOrderQueryService publicOrderQueryService;
    private final MercadoPagoSyncService mercadoPagoSyncService;

    public PublicOrderController(
            PublicOrderQueryService publicOrderQueryService,
            MercadoPagoSyncService mercadoPagoSyncService
    ) {
        this.publicOrderQueryService = publicOrderQueryService;
        this.mercadoPagoSyncService = mercadoPagoSyncService;
    }

    @GetMapping("/{orderNumber}")
    public ResponseEntity<PublicOrderStatusResponse> getPublicOrderStatus(
            @PathVariable String orderNumber,
            @RequestParam(name = "token", required = false) String token,
            HttpServletRequest request
    ) {
        return ResponseEntity.ok(publicOrderQueryService.getOrderByNumberAndToken(request, orderNumber, token));
    }

    @PostMapping("/{orderNumber}/sync-payment")
    public ResponseEntity<PublicOrderStatusResponse> syncPublicOrderPayment(
            @PathVariable String orderNumber,
            @RequestParam(name = "token", required = false) String token,
            @RequestParam(name = "paymentId", required = false) String paymentId,
            HttpServletRequest request
    ) {
        return ResponseEntity.ok(
                mercadoPagoSyncService.syncPublicOrderPayment(request, orderNumber, token, paymentId)
        );
    }
}
