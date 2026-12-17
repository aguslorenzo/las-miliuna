package com.miliuna.api.order.service;

import com.miliuna.api.common.exception.BusinessConflictException;
import com.miliuna.api.common.exception.ResourceNotFoundException;
import com.miliuna.api.order.api.dto.MercadoPagoWebhookPayload;
import com.miliuna.api.order.domain.Order;
import com.miliuna.api.order.domain.OrderRepository;
import com.miliuna.api.order.domain.PaymentEventSource;
import com.miliuna.api.order.gateway.MercadoPagoSignatureValidator;
import com.miliuna.api.order.gateway.PaymentGatewayPort;
import com.miliuna.api.order.gateway.PaymentInfoResult;
import com.miliuna.api.order.notification.OrderNotificationPort;
import com.miliuna.api.order.notification.OrderPaidNotificationPayload;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.UUID;

@Service
public class MercadoPagoWebhookService {

    private static final Logger log = LoggerFactory.getLogger(MercadoPagoWebhookService.class);

    private final MercadoPagoSignatureValidator signatureValidator;
    private final PaymentGatewayPort paymentGatewayPort;
    private final OrderRepository orderRepository;
    private final WebhookOrderTxService webhookOrderTxService;
    private final OrderNotificationPort orderNotificationPort;

    public MercadoPagoWebhookService(
            MercadoPagoSignatureValidator signatureValidator,
            PaymentGatewayPort paymentGatewayPort,
            OrderRepository orderRepository,
            WebhookOrderTxService webhookOrderTxService,
            OrderNotificationPort orderNotificationPort
    ) {
        this.signatureValidator = signatureValidator;
        this.paymentGatewayPort = paymentGatewayPort;
        this.orderRepository = orderRepository;
        this.webhookOrderTxService = webhookOrderTxService;
        this.orderNotificationPort = orderNotificationPort;
    }

    /**
     * Deliberately NOT @Transactional:
     * 1. Early return 200 OK no-op for non-payment topics (e.g., merchant_order, test pings).
     * 2. Fail-closed HMAC-SHA256 x-signature verification.
     * 3. Server-to-server GET /v1/payments/{id} outside any DB transaction.
     * 4. Delegate atomic DB state transition & ledger settlement to WebhookOrderTxService.
     * 5. After DB commit, invoke OrderNotificationPort with an immutable DTO.
     */
    public void handleWebhook(
            MercadoPagoWebhookPayload payload,
            String queryType,
            String queryTopic,
            String queryDataId,
            String queryId,
            String xSignatureHeader,
            String xRequestIdHeader
    ) {
        String resolvedType = resolveEventType(payload, queryType, queryTopic);
        if (resolvedType == null || !"payment".equalsIgnoreCase(resolvedType.trim())) {
            log.debug("Ignoring non-payment MercadoPago webhook notification (type/topic={})", resolvedType);
            return;
        }

        String paymentId = resolvePaymentId(payload, queryDataId, queryId);
        if (paymentId == null || paymentId.isBlank()) {
            log.debug("Ignoring MercadoPago payment webhook without paymentId");
            return;
        }

        // 1. Cryptographic signature check (fail-closed)
        signatureValidator.validateSignatureOrThrow(xSignatureHeader, xRequestIdHeader, paymentId);

        // 2. Server-to-server payment state verification (outside DB transaction)
        PaymentInfoResult paymentInfo = paymentGatewayPort.getPaymentInfo(paymentId);

        UUID orderId = parseExternalReferenceOrThrow(paymentInfo.externalReference());
        Order orderSnapshot = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("No se encontró la orden asociada al pago: " + orderId));

        if (paymentInfo.currencyId() == null || !"ARS".equalsIgnoreCase(paymentInfo.currencyId().trim())) {
            throw new BusinessConflictException(
                    "La moneda del pago en MercadoPago (" + paymentInfo.currencyId() + ") no coincide con la moneda esperada (ARS)."
            );
        }
        if (paymentInfo.transactionAmount() == null
                || paymentInfo.transactionAmount().compareTo(orderSnapshot.getTotalAmount()) != 0) {
            throw new BusinessConflictException(
                    "El monto abonado en MercadoPago ($" + paymentInfo.transactionAmount()
                            + ") no coincide con el total de la orden ($" + orderSnapshot.getTotalAmount() + ")."
            );
        }

        // 3. Transactional processing with pessimistic locks (commits upon return)
        Optional<OrderPaidNotificationPayload> notificationPayloadOpt =
                webhookOrderTxService.processVerifiedPayment(
                        orderId,
                        paymentInfo,
                        PaymentEventSource.WEBHOOK,
                        xRequestIdHeader
                );

        // 4. Post-commit notification outside transaction using immutable DTO
        notificationPayloadOpt.ifPresent(notificationPayload -> {
            try {
                orderNotificationPort.notifyOrderPaid(notificationPayload);
            } catch (Exception ex) {
                log.error("Failed to dispatch post-commit order notification for order {}: {}",
                        notificationPayload.orderNumber(), ex.getMessage(), ex);
            }
        });
    }

    private String resolveEventType(MercadoPagoWebhookPayload payload, String queryType, String queryTopic) {
        if (payload != null) {
            if (payload.type() != null && !payload.type().isBlank()) {
                return payload.type();
            }
            if (payload.topic() != null && !payload.topic().isBlank()) {
                return payload.topic();
            }
            if (payload.action() != null && payload.action().toLowerCase().startsWith("payment.")) {
                return "payment";
            }
        }
        if (queryType != null && !queryType.isBlank()) {
            return queryType;
        }
        if (queryTopic != null && !queryTopic.isBlank()) {
            return queryTopic;
        }
        return null;
    }

    private String resolvePaymentId(MercadoPagoWebhookPayload payload, String queryDataId, String queryId) {
        if (queryDataId != null && !queryDataId.isBlank()) {
            return queryDataId.trim();
        }
        if (payload != null && payload.data() != null && payload.data().id() != null && !payload.data().id().isBlank()) {
            return payload.data().id().trim();
        }
        if (queryId != null && !queryId.isBlank()) {
            return queryId.trim();
        }
        return null;
    }

    private UUID parseExternalReferenceOrThrow(String externalReference) {
        if (externalReference == null || externalReference.isBlank()) {
            throw new BusinessConflictException("El pago de MercadoPago no contiene external_reference.");
        }
        try {
            return UUID.fromString(externalReference.trim());
        } catch (IllegalArgumentException ex) {
            throw new BusinessConflictException("El external_reference del pago no es un UUID de orden válido: " + externalReference);
        }
    }
}
