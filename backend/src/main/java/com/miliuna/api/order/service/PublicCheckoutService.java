package com.miliuna.api.order.service;

import com.miliuna.api.common.context.StoreContextResolver;
import com.miliuna.api.common.exception.PaymentGatewayException;
import com.miliuna.api.order.api.dto.CheckoutRequest;
import com.miliuna.api.order.api.dto.CheckoutResponse;
import com.miliuna.api.order.gateway.CreatePreferenceCommand;
import com.miliuna.api.order.gateway.PaymentGatewayPort;
import com.miliuna.api.order.gateway.PreferenceResult;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class PublicCheckoutService {

    private static final Logger log = LoggerFactory.getLogger(PublicCheckoutService.class);

    private final StoreContextResolver storeContextResolver;
    private final CheckoutTxService checkoutTxService;
    private final PaymentGatewayPort paymentGatewayPort;

    public PublicCheckoutService(
            StoreContextResolver storeContextResolver,
            CheckoutTxService checkoutTxService,
            PaymentGatewayPort paymentGatewayPort
    ) {
        this.storeContextResolver = storeContextResolver;
        this.checkoutTxService = checkoutTxService;
        this.paymentGatewayPort = paymentGatewayPort;
    }

    /**
     * Deliberately NOT @Transactional so that database locks from Phase 1 are released
     * before executing the external HTTP call to MercadoPago in Phase 2.
     */
    public CheckoutResponse checkout(HttpServletRequest httpRequest, CheckoutRequest request) {
        UUID storeId = storeContextResolver.resolvePublicStoreId(httpRequest);

        // Phase 1: Atomic stock reservation & order creation (commits and releases FOR UPDATE locks)
        CheckoutTxService.ReservedOrderContext reserved =
                checkoutTxService.reserveStockAndCreatePendingOrder(storeId, request);

        // Phase 2: External HTTP call to MercadoPago without holding any DB connection/lock
        PreferenceResult preference;
        try {
            CreatePreferenceCommand command = new CreatePreferenceCommand(
                    reserved.orderId(),
                    reserved.orderNumber(),
                    reserved.publicAccessToken(),
                    reserved.totalAmount(),
                    reserved.createdAt(),
                    reserved.reservationExpiresAt(),
                    reserved.customerName(),
                    reserved.customerEmail(),
                    reserved.preferenceItems()
            );
            preference = paymentGatewayPort.createPreference(command);
        } catch (Exception ex) {
            log.warn("Checkout Phase 2 failed for order {}: {}. Triggering immediate stock compensation.",
                    reserved.orderNumber(), ex.getMessage());
            checkoutTxService.compensateFailedCheckout(reserved.orderId(), ex.getMessage());
            if (ex instanceof PaymentGatewayException pge) {
                throw pge;
            }
            throw new PaymentGatewayException(
                    "No fue posible generar la preferencia de pago en MercadoPago. El stock reservado fue liberado.",
                    ex
            );
        }

        // Phase 3A: Persist mp_preference_id and mp_checkout_url in a fast, dedicated transaction
        checkoutTxService.attachPreferenceData(reserved.orderId(), preference.preferenceId(), preference.checkoutUrl());

        return new CheckoutResponse(
                reserved.orderId(),
                reserved.orderNumber(),
                reserved.status(),
                reserved.publicAccessToken(),
                preference.preferenceId(),
                preference.checkoutUrl(),
                reserved.reservationExpiresAt(),
                reserved.fulfillmentType(),
                reserved.subtotalAmount(),
                reserved.totalAmount(),
                reserved.shippingEstimateAmount(),
                reserved.shippingEstimateLabel()
        );
    }
}
