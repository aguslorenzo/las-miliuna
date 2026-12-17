package com.miliuna.api.order.service;

import com.miliuna.api.common.context.StoreContextResolver;
import com.miliuna.api.common.exception.ResourceNotFoundException;
import com.miliuna.api.order.api.dto.PublicOrderItemResponse;
import com.miliuna.api.order.api.dto.PublicOrderStatusResponse;
import com.miliuna.api.order.domain.FulfillmentType;
import com.miliuna.api.order.domain.Order;
import com.miliuna.api.order.domain.OrderItem;
import com.miliuna.api.order.domain.OrderItemRepository;
import com.miliuna.api.order.domain.OrderRepository;
import com.miliuna.api.order.domain.OrderStatus;
import com.miliuna.api.order.notification.WhatsappLinkBuilder;
import com.miliuna.api.store.domain.Store;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.List;
import java.util.Map;

@Service
public class PublicOrderQueryService {

    private final StoreContextResolver storeContextResolver;
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final WhatsappLinkBuilder whatsappLinkBuilder;

    public PublicOrderQueryService(
            StoreContextResolver storeContextResolver,
            OrderRepository orderRepository,
            OrderItemRepository orderItemRepository,
            WhatsappLinkBuilder whatsappLinkBuilder
    ) {
        this.storeContextResolver = storeContextResolver;
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.whatsappLinkBuilder = whatsappLinkBuilder;
    }

    @Transactional(readOnly = true)
    public PublicOrderStatusResponse getOrderByNumberAndToken(
            HttpServletRequest request,
            String orderNumber,
            String token
    ) {
        if (orderNumber == null || orderNumber.isBlank() || token == null || token.isBlank()) {
            throw new ResourceNotFoundException("No se encontró la orden solicitada.");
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

        List<OrderItem> items = orderItemRepository.findByOrderIdOrderByCreatedAtAsc(order.getId());
        List<PublicOrderItemResponse> itemResponses = items.stream()
                .map(PublicOrderItemResponse::from)
                .toList();

        String whatsappUrl = whatsappLinkBuilder.buildOrderCoordinationUrl(
                store.getWhatsappPhone(),
                order,
                items
        );

        String activeCheckoutUrl = null;
        if (order.getStatus() == OrderStatus.PENDING_PAYMENT
                && order.getMpCheckoutUrl() != null
                && !order.getMpCheckoutUrl().isBlank()
                && (order.getReservationExpiresAt() == null || order.getReservationExpiresAt().isAfter(Instant.now()))) {
            activeCheckoutUrl = order.getMpCheckoutUrl();
        }

        return new PublicOrderStatusResponse(
                order.getId(),
                order.getOrderNumber(),
                order.getStatus(),
                order.getMpPaymentId(),
                order.getMpPaymentStatus(),
                order.getMpPaymentStatusDetail(),
                activeCheckoutUrl,
                order.getFulfillmentType(),
                order.getSubtotalAmount(),
                order.getShippingAmount(),
                order.getTotalAmount(),
                buildNonSensitiveDeliverySummary(order),
                order.getReservationExpiresAt(),
                order.getPaidAt(),
                order.getCreatedAt(),
                itemResponses,
                whatsappUrl
        );
    }

    private String buildNonSensitiveDeliverySummary(Order order) {
        if (order.getFulfillmentType() == FulfillmentType.STORE_PICKUP) {
            return "Retiro en el local físico";
        }
        Map<String, Object> address = order.getShippingAddress();
        if (address == null) {
            return "Envío a domicilio (a coordinar por WhatsApp)";
        }
        Object city = address.get("city");
        Object zipCode = address.get("zipCode");
        StringBuilder sb = new StringBuilder("Envío a domicilio");
        if (city != null || zipCode != null) {
            sb.append(" — ");
            if (city != null) {
                sb.append(city);
            }
            if (zipCode != null) {
                if (city != null) {
                    sb.append(" ");
                }
                sb.append("(CP ").append(zipCode).append(")");
            }
        }
        return sb.toString();
    }
}
