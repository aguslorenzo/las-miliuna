package com.miliuna.api.order.notification;

public interface OrderNotificationPort {

    void notifyOrderPaid(OrderPaidNotificationPayload payload);
}
