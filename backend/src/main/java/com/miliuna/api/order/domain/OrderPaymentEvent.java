package com.miliuna.api.order.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "order_payment_events")
@Getter
@Setter
@NoArgsConstructor
public class OrderPaymentEvent {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "store_id", nullable = false, updatable = false)
    private UUID storeId;

    @Column(name = "order_id", nullable = false, updatable = false)
    private UUID orderId;

    @Column(name = "mp_payment_id", length = 100, updatable = false)
    private String mpPaymentId;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_source", nullable = false, length = 30, updatable = false)
    private PaymentEventSource eventSource;

    @Column(name = "mp_status", nullable = false, length = 40, updatable = false)
    private String mpStatus;

    @Column(name = "mp_status_detail", length = 80, updatable = false)
    private String mpStatusDetail;

    @Column(name = "mp_payment_method_id", length = 50, updatable = false)
    private String mpPaymentMethodId;

    @Column(name = "mp_payment_type_id", length = 40, updatable = false)
    private String mpPaymentTypeId;

    @Column(name = "transaction_amount", precision = 12, scale = 2, updatable = false)
    private BigDecimal transactionAmount;

    @Column(name = "x_request_id", length = 100, updatable = false)
    private String xRequestId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void prePersist() {
        if (this.id == null) {
            this.id = UUID.randomUUID();
        }
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }
}
