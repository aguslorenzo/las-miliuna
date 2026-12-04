package com.miliuna.api.order.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class LoggingOrderNotificationAdapter implements OrderNotificationPort {

    private static final Logger log = LoggerFactory.getLogger(LoggingOrderNotificationAdapter.class);

    @Override
    public void notifyOrderPaid(OrderPaidNotificationPayload payload) {
        log.info(
                "OrderNotification [PAID]: orderNumber={}, orderId={}, mpPaymentId={}, totalAmount={}, fulfillment={}, customerName={}, itemsCount={}",
                payload.orderNumber(),
                payload.orderId(),
                payload.mpPaymentId(),
                payload.totalAmount(),
                payload.fulfillmentType(),
                payload.customerName(),
                payload.items() != null ? payload.items().size() : 0
        );
    }
}
