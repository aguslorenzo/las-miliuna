package com.miliuna.api.order.service;

import com.miliuna.api.common.context.StoreContextResolver;
import com.miliuna.api.common.exception.BusinessConflictException;
import com.miliuna.api.common.exception.ResourceNotFoundException;
import com.miliuna.api.order.api.dto.AdminOrderDetailResponse;
import com.miliuna.api.order.api.dto.PublicOrderStatusResponse;
import com.miliuna.api.order.config.MercadoPagoProperties;
import com.miliuna.api.order.domain.Order;
import com.miliuna.api.order.domain.OrderRepository;
import com.miliuna.api.order.domain.OrderStatus;
import com.miliuna.api.order.domain.PaymentEventSource;
import com.miliuna.api.order.domain.PaymentMethod;
import com.miliuna.api.order.gateway.PaymentGatewayPort;
import com.miliuna.api.order.gateway.PaymentInfoResult;
import com.miliuna.api.order.notification.OrderNotificationPort;
import com.miliuna.api.order.notification.OrderPaidNotificationPayload;
import com.miliuna.api.store.domain.Store;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
public class MercadoPagoSyncService {

    private static final Logger log = LoggerFactory.getLogger(MercadoPagoSyncService.class);
    private static final int MAX_COOLDOWN_ENTRIES = 500;

    private static final Set<OrderStatus> ALREADY_PAID_STATUSES = EnumSet.of(
            OrderStatus.PAID,
            OrderStatus.PAID_PENDING_DISPATCH,
            OrderStatus.PAID_STOCK_CONFLICT,
            OrderStatus.READY_FOR_PICKUP,
            OrderStatus.SHIPPED,
            OrderStatus.COMPLETED
    );

    private final StoreContextResolver storeContextResolver;
    private final OrderRepository orderRepository;
    private final PaymentGatewayPort paymentGatewayPort;
    private final WebhookOrderTxService webhookOrderTxService;
    private final OrderNotificationPort orderNotificationPort;
    private final PublicOrderQueryService publicOrderQueryService;
    private final AdminOrderQueryService adminOrderQueryService;
    private final MercadoPagoProperties mpProperties;

    private final ConcurrentHashMap<UUID, Instant> lastPublicSyncByOrderId = new ConcurrentHashMap<>();

    public MercadoPagoSyncService(
            StoreContextResolver storeContextResolver,
            OrderRepository orderRepository,
            PaymentGatewayPort paymentGatewayPort,
            WebhookOrderTxService webhookOrderTxService,
            OrderNotificationPort orderNotificationPort,
            PublicOrderQueryService publicOrderQueryService,
            AdminOrderQueryService adminOrderQueryService,
            MercadoPagoProperties mpProperties
    ) {
        this.storeContextResolver = storeContextResolver;
        this.orderRepository = orderRepository;
        this.paymentGatewayPort = paymentGatewayPort;
        this.webhookOrderTxService = webhookOrderTxService;
        this.orderNotificationPort = orderNotificationPort;
        this.publicOrderQueryService = publicOrderQueryService;
        this.adminOrderQueryService = adminOrderQueryService;
        this.mpProperties = mpProperties;
    }

    /**
     * Deliberately NOT @Transactional so external HTTP calls to MercadoPago never hold DB locks.
     */
    public PublicOrderStatusResponse syncPublicOrderPayment(
            HttpServletRequest request,
            String orderNumber,
            String token,
            String optionalPaymentId
    ) {
        if (orderNumber == null || orderNumber.isBlank() || token == null || token.isBlank()) {
            throw new ResourceNotFoundException("No se encontró la orden solicitada.");
        }

        Store store = storeContextResolver.resolvePublicStore(request);
        Order order = orderRepository.findByStoreIdAndOrderNumber(store.getId(), orderNumber.trim())
                .orElseThrow(() -> new ResourceNotFoundException("No se encontró la orden solicitada."));

        verifyPublicTokenOrThrow(order, token);

        // Guardrail 1: Short-circuit for already paid or cancelled orders (and non-MP orders)
        if (ALREADY_PAID_STATUSES.contains(order.getStatus())
                || order.getStatus() == OrderStatus.CANCELLED
                || order.getPaymentMethod() != PaymentMethod.MERCADOPAGO) {
            return publicOrderQueryService.getOrderByNumberAndToken(request, orderNumber, token);
        }

        // Guardrail 2: Per-order cooldown (bounded map for Render 512 MB RAM)
        if (!tryAcquireCooldownSlot(order.getId())) {
            log.debug("Public sync-payment skipped due to cooldown for order {}", order.getOrderNumber());
            return publicOrderQueryService.getOrderByNumberAndToken(request, orderNumber, token);
        }

        reconcileOrderWithMercadoPago(order, optionalPaymentId);

        return publicOrderQueryService.getOrderByNumberAndToken(request, orderNumber, token);
    }

    /**
     * Deliberately NOT @Transactional so external HTTP calls to MercadoPago never hold DB locks.
     */
    public AdminOrderDetailResponse syncAdminOrderPayment(UUID orderId) {
        UUID storeId = storeContextResolver.resolveAdminStoreId();
        Order order = orderRepository.findByIdAndStoreId(orderId, storeId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No se encontró la orden con identificador: " + orderId
                ));

        if (order.getPaymentMethod() != PaymentMethod.MERCADOPAGO) {
            throw new BusinessConflictException(
                    "Solo se puede sincronizar con MercadoPago órdenes cuyo método de pago sea MERCADOPAGO."
            );
        }

        if (ALREADY_PAID_STATUSES.contains(order.getStatus())) {
            return adminOrderQueryService.getOrderDetail(orderId);
        }

        if (order.getStatus() != OrderStatus.PENDING_PAYMENT && order.getStatus() != OrderStatus.EXPIRED) {
            throw new BusinessConflictException(
                    "Solo se puede verificar el pago en MercadoPago para órdenes en estado PENDING_PAYMENT o EXPIRED. Estado actual: "
                            + order.getStatus() + "."
            );
        }

        reconcileOrderWithMercadoPago(order, null);

        return adminOrderQueryService.getOrderDetail(orderId);
    }

    private void reconcileOrderWithMercadoPago(Order order, String optionalPaymentId) {
        Optional<PaymentInfoResult> paymentInfoOpt = fetchVerifiedPaymentFromGateway(order, optionalPaymentId);
        if (paymentInfoOpt.isEmpty()) {
            return;
        }

        PaymentInfoResult paymentInfo = paymentInfoOpt.get();
        if (paymentInfo.currencyId() == null || !"ARS".equalsIgnoreCase(paymentInfo.currencyId().trim())) {
            log.warn("Active sync ignored payment {} for order {}: unexpected currency {}",
                    paymentInfo.paymentId(), order.getOrderNumber(), paymentInfo.currencyId());
            return;
        }
        if (paymentInfo.transactionAmount() == null
                || paymentInfo.transactionAmount().compareTo(order.getTotalAmount()) != 0) {
            log.warn("Active sync ignored payment {} for order {}: amount mismatch (MP={}, order={})",
                    paymentInfo.paymentId(), order.getOrderNumber(),
                    paymentInfo.transactionAmount(), order.getTotalAmount());
            return;
        }

        Optional<OrderPaidNotificationPayload> notificationPayloadOpt =
                webhookOrderTxService.processVerifiedPayment(
                        order.getId(),
                        paymentInfo,
                        PaymentEventSource.ACTIVE_SYNC,
                        null
                );

        notificationPayloadOpt.ifPresent(notificationPayload -> {
            try {
                orderNotificationPort.notifyOrderPaid(notificationPayload);
            } catch (Exception ex) {
                log.error("Failed to dispatch post-commit order notification after active sync for order {}: {}",
                        notificationPayload.orderNumber(), ex.getMessage(), ex);
            }
        });
    }

    private Optional<PaymentInfoResult> fetchVerifiedPaymentFromGateway(Order order, String optionalPaymentId) {
        if (optionalPaymentId != null && !optionalPaymentId.isBlank()) {
            try {
                PaymentInfoResult directPayment = paymentGatewayPort.getPaymentInfo(optionalPaymentId.trim());
                if (directPayment != null
                        && directPayment.externalReference() != null
                        && order.getId().toString().equals(directPayment.externalReference().trim())) {
                    return Optional.of(directPayment);
                }
                log.warn("Active sync direct payment {} did not match order {} external_reference; falling back to search.",
                        optionalPaymentId, order.getOrderNumber());
            } catch (Exception ex) {
                log.warn("Active sync direct lookup failed for payment {} on order {}: {}. Falling back to search.",
                        optionalPaymentId, order.getOrderNumber(), ex.getMessage());
            }
        }
        return paymentGatewayPort.findLatestPaymentByExternalReference(order.getId());
    }

    private boolean tryAcquireCooldownSlot(UUID orderId) {
        int cooldownSeconds = Math.max(0, mpProperties.getSyncCooldownSeconds());
        if (cooldownSeconds == 0) {
            return true;
        }

        Instant now = Instant.now();
        purgeExpiredEntriesIfNeeded(now, cooldownSeconds);

        AtomicBoolean acquired = new AtomicBoolean(false);
        lastPublicSyncByOrderId.compute(orderId, (key, previous) -> {
            if (previous == null || Duration.between(previous, now).getSeconds() >= cooldownSeconds) {
                acquired.set(true);
                return now;
            }
            return previous;
        });
        return acquired.get();
    }

    private void purgeExpiredEntriesIfNeeded(Instant now, int cooldownSeconds) {
        if (lastPublicSyncByOrderId.size() < MAX_COOLDOWN_ENTRIES) {
            return;
        }
        Instant expiryThreshold = now.minusSeconds(cooldownSeconds);
        lastPublicSyncByOrderId.entrySet().removeIf(entry -> entry.getValue().isBefore(expiryThreshold));
        if (lastPublicSyncByOrderId.size() >= MAX_COOLDOWN_ENTRIES) {
            lastPublicSyncByOrderId.clear();
        }
    }

    void clearCooldownCacheForTests() {
        lastPublicSyncByOrderId.clear();
    }

    private void verifyPublicTokenOrThrow(Order order, String token) {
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
    }
}
