-- =============================================================================
-- V8__add_mp_payment_audit_and_checkout_url.sql
-- Las Miliuna — MercadoPago Checkout Pro Hardening: Checkout URL Persistence,
-- Payment Metadata on Orders & Append-Only Order Payment Events Audit Table
-- =============================================================================

-- 1. Orders: persist checkout URL (for payment resumption) and MP payment metadata
ALTER TABLE orders
    ADD COLUMN mp_checkout_url TEXT,
    ADD COLUMN mp_payment_status VARCHAR(40),
    ADD COLUMN mp_payment_status_detail VARCHAR(80),
    ADD COLUMN mp_payment_method_id VARCHAR(50),
    ADD COLUMN mp_payment_type_id VARCHAR(40);

-- 2. Order Payment Events: immutable append-only audit trail for webhooks, active syncs & demo
CREATE TABLE order_payment_events (
    id                   UUID           PRIMARY KEY,
    store_id             UUID           NOT NULL REFERENCES stores(id) ON DELETE CASCADE,
    order_id             UUID           NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
    mp_payment_id        VARCHAR(100),
    event_source         VARCHAR(30)    NOT NULL,
    mp_status            VARCHAR(40)    NOT NULL,
    mp_status_detail     VARCHAR(80),
    mp_payment_method_id VARCHAR(50),
    mp_payment_type_id   VARCHAR(40),
    transaction_amount   NUMERIC(12, 2),
    x_request_id         VARCHAR(100),
    created_at           TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_order_payment_events_source CHECK (event_source IN ('WEBHOOK', 'ACTIVE_SYNC', 'DEMO'))
);

CREATE INDEX idx_order_payment_events_order_created
    ON order_payment_events (order_id, created_at DESC);

CREATE INDEX idx_order_payment_events_mp_payment
    ON order_payment_events (mp_payment_id)
    WHERE mp_payment_id IS NOT NULL;
