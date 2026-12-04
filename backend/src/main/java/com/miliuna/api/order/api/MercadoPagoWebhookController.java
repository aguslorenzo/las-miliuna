package com.miliuna.api.order.api;

import com.miliuna.api.order.api.dto.MercadoPagoWebhookPayload;
import com.miliuna.api.order.service.MercadoPagoWebhookService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/public/webhooks/mercadopago")
public class MercadoPagoWebhookController {

    private final MercadoPagoWebhookService webhookService;

    public MercadoPagoWebhookController(MercadoPagoWebhookService webhookService) {
        this.webhookService = webhookService;
    }

    @PostMapping
    public ResponseEntity<Map<String, String>> receiveWebhook(
            @RequestBody(required = false) MercadoPagoWebhookPayload payload,
            @RequestParam(name = "type", required = false) String queryType,
            @RequestParam(name = "topic", required = false) String queryTopic,
            @RequestParam(name = "data.id", required = false) String queryDataId,
            @RequestParam(name = "id", required = false) String queryId,
            @RequestHeader(name = "x-signature", required = false) String xSignature,
            @RequestHeader(name = "x-request-id", required = false) String xRequestId
    ) {
        webhookService.handleWebhook(
                payload,
                queryType,
                queryTopic,
                queryDataId,
                queryId,
                xSignature,
                xRequestId
        );
        return ResponseEntity.ok(Map.of("status", "OK"));
    }
}
