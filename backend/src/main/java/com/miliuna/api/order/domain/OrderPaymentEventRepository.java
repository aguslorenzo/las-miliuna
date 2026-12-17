package com.miliuna.api.order.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface OrderPaymentEventRepository extends JpaRepository<OrderPaymentEvent, UUID> {

    List<OrderPaymentEvent> findByOrderIdOrderByCreatedAtDesc(UUID orderId);
}
