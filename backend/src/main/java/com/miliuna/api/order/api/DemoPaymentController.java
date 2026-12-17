package com.miliuna.api.order.api;

import com.miliuna.api.common.context.StoreContextResolver;
import com.miliuna.api.common.exception.ResourceNotFoundException;
import com.miliuna.api.order.api.dto.PublicOrderStatusResponse;
import com.miliuna.api.order.domain.Order;
import com.miliuna.api.order.domain.OrderRepository;
import com.miliuna.api.order.domain.PaymentEventSource;
import com.miliuna.api.order.gateway.PaymentInfoResult;
import com.miliuna.api.order.service.PublicOrderQueryService;
import com.miliuna.api.order.service.WebhookOrderTxService;
import com.miliuna.api.store.domain.Store;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;

@RestController
@RequestMapping("/api/v1/public/demo/orders")
@Profile("demo")
@ConditionalOnProperty(prefix = "app.mercadopago", name = "mode", havingValue = "demo")
@Tag(name = "Demo Payment Simulator", description = "Simulador de pago exclusivo para el entorno demo local")
public class DemoPaymentController {

    private final StoreContextResolver storeContextResolver;
    private final OrderRepository orderRepository;
    private final WebhookOrderTxService webhookOrderTxService;
    private final PublicOrderQueryService publicOrderQueryService;

    public DemoPaymentController(
            StoreContextResolver storeContextResolver,
            OrderRepository orderRepository,
            WebhookOrderTxService webhookOrderTxService,
            PublicOrderQueryService publicOrderQueryService
    ) {
        this.storeContextResolver = storeContextResolver;
        this.orderRepository = orderRepository;
        this.webhookOrderTxService = webhookOrderTxService;
        this.publicOrderQueryService = publicOrderQueryService;
    }

    @PostMapping("/{orderNumber}/simulate-payment")
    @Operation(summary = "Simular el resultado de un pago en modo demo (approved o rejected)")
    public ResponseEntity<PublicOrderStatusResponse> simulatePayment(
            @PathVariable String orderNumber,
            @RequestParam(name = "token", required = false) String token,
            @RequestParam(name = "outcome", defaultValue = "approved") String outcome,
            HttpServletRequest request
    ) {
        if (orderNumber == null || orderNumber.isBlank() || token == null || token.isBlank()) {
            throw new ResourceNotFoundException("No se encontró la orden solicitada.");
        }

        String normalizedOutcome = outcome == null ? "" : outcome.trim().toLowerCase(Locale.ROOT);
        if (!"approved".equals(normalizedOutcome) && !"rejected".equals(normalizedOutcome)) {
            throw new IllegalArgumentException("El parámetro outcome debe ser 'approved' o 'rejected'.");
        }

        Store store = storeContextResolver.resolvePublicStore(request);
        Order order = orderRepository.findByStoreIdAndOrderNumber(store.getId(), orderNumber.trim())
                .orElseThrow(() -> new ResourceNotFoundException("No se encontró la orden solicitada."));

        String expectedToken = order.getPublicAccessToken();
        if (expectedToken == null || expectedToken.isBlank()) {
            throw new ResourceNotFoundException("No se encontró la orden solicitada.");
        }

        boolean tokenMatches = MessageDigest.isEqual(
                expectedToken.getBytes(StandardCharsets.UTF_8),
                token.trim().getBytes(StandardCharsets.UTF_8)
        );
        if (!tokenMatches) {
            throw new ResourceNotFoundException("No se encontró la orden solicitada.");
        }

        PaymentInfoResult syntheticPayment = new PaymentInfoResult(
                "DEMO-PAY-" + order.getOrderNumber(),
                normalizedOutcome,
                order.getId().toString(),
                order.getTotalAmount(),
                "ARS",
                "approved".equals(normalizedOutcome) ? "accredited" : "cc_rejected_other_reason",
                "demo_card",
                "credit_card"
        );
        webhookOrderTxService.processVerifiedPayment(order.getId(), syntheticPayment, PaymentEventSource.DEMO, null);

        return ResponseEntity.ok(
                publicOrderQueryService.getOrderByNumberAndToken(request, orderNumber, token)
        );
    }
}
