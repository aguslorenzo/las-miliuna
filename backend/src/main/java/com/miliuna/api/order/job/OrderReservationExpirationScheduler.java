package com.miliuna.api.order.job;

import com.miliuna.api.order.config.CheckoutProperties;
import com.miliuna.api.order.domain.OrderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@Component
public class OrderReservationExpirationScheduler {

    private static final Logger log = LoggerFactory.getLogger(OrderReservationExpirationScheduler.class);

    private final OrderRepository orderRepository;
    private final OrderExpirationTxService orderExpirationTxService;
    private final CheckoutProperties checkoutProperties;

    public OrderReservationExpirationScheduler(
            OrderRepository orderRepository,
            OrderExpirationTxService orderExpirationTxService,
            CheckoutProperties checkoutProperties
    ) {
        this.orderRepository = orderRepository;
        this.orderExpirationTxService = orderExpirationTxService;
        this.checkoutProperties = checkoutProperties;
    }

    @Scheduled(fixedDelayString = "${app.checkout.expiration-job-interval-ms:60000}")
    public int expireOverdueReservations() {
        Instant cutoff = Instant.now().minus(checkoutProperties.getExpirationGraceSeconds(), ChronoUnit.SECONDS);
        List<UUID> candidateOrderIds = orderRepository.findExpiredPendingOrderIds(cutoff);
        if (candidateOrderIds.isEmpty()) {
            return 0;
        }

        int expiredCount = 0;
        for (UUID orderId : candidateOrderIds) {
            try {
                boolean expired = orderExpirationTxService.expireOrderIsolated(orderId);
                if (expired) {
                    expiredCount++;
                }
            } catch (Exception ex) {
                log.error("OrderExpirationJob: Failed to expire order {}: {}", orderId, ex.getMessage(), ex);
            }
        }
        return expiredCount;
    }
}
