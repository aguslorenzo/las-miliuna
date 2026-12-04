package com.miliuna.api.order.domain;

public enum OrderStatus {
    PENDING_PAYMENT,
    RESERVED_IG_LIVE,
    PAID,
    PAID_PENDING_DISPATCH,
    PAID_STOCK_CONFLICT,
    READY_FOR_PICKUP,
    SHIPPED,
    COMPLETED,
    CANCELLED,
    EXPIRED
}
