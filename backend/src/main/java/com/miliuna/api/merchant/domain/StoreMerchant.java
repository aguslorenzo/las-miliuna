package com.miliuna.api.merchant.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "store_merchants")
@Getter
@Setter
@NoArgsConstructor
public class StoreMerchant {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "store_id", nullable = false)
    private UUID storeId;

    @Column(name = "merchant_id", nullable = false)
    private UUID merchantId;

    @Column(name = "sku_prefix", nullable = false, length = 20)
    private String skuPrefix;

    @Column(name = "fee_due_day")
    private Integer feeDueDay;

    @Column(name = "commission_percentage", nullable = false, precision = 5, scale = 2)
    private BigDecimal commissionPercentage = BigDecimal.ZERO;

    @Column(name = "monthly_rent_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal monthlyRentAmount = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "plan_tier", nullable = false, length = 30)
    private PlanTier planTier = PlanTier.FREE;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void prePersist() {
        if (this.id == null) {
            this.id = UUID.randomUUID();
        }
        Instant now = Instant.now();
        if (this.createdAt == null) {
            this.createdAt = now;
        }
        if (this.updatedAt == null) {
            this.updatedAt = now;
        }
        if (this.commissionPercentage == null) {
            this.commissionPercentage = BigDecimal.ZERO;
        }
        if (this.monthlyRentAmount == null) {
            this.monthlyRentAmount = BigDecimal.ZERO;
        }
        if (this.planTier == null) {
            this.planTier = PlanTier.FREE;
        }
    }

    @PreUpdate
    void preUpdate() {
        this.updatedAt = Instant.now();
    }
}
