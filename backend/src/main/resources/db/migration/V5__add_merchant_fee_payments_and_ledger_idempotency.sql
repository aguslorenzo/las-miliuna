-- =============================================================================
-- V5__add_merchant_fee_payments_and_ledger_idempotency.sql
-- Las Mili y Una — Spec 4: Ledger Idempotency, Independent Monthly Fee Payments & Dashboard Indexes
-- =============================================================================

-- 1. Merchant Ledger Entries: optional client idempotency key for payouts and manual adjustments
ALTER TABLE merchant_ledger_entries
    ADD COLUMN idempotency_key VARCHAR(100);

CREATE UNIQUE INDEX uq_ledger_store_merchant_idempotency
    ON merchant_ledger_entries (store_id, merchant_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;

-- 2. Merchant Fee Payments: 100% independent monthly space rent tracking (no FK to merchant_ledger_entries)
CREATE TABLE merchant_fee_payments (
    id                 UUID           PRIMARY KEY,
    store_id           UUID           NOT NULL REFERENCES stores(id) ON DELETE CASCADE,
    merchant_id        UUID           NOT NULL REFERENCES merchants(id) ON DELETE RESTRICT,
    billing_period     VARCHAR(7)     NOT NULL,
    amount             NUMERIC(12, 2) NOT NULL,
    payment_method     VARCHAR(30)    NOT NULL,
    paid_at            TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    notes              TEXT,
    created_by_user_id UUID           REFERENCES users(id) ON DELETE SET NULL,
    created_at         TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_merchant_fee_payments_store_merchant_period UNIQUE (store_id, merchant_id, billing_period),
    CONSTRAINT chk_merchant_fee_payments_billing_period CHECK (billing_period ~ '^\d{4}-(0[1-9]|1[0-2])$'),
    CONSTRAINT chk_merchant_fee_payments_amount CHECK (amount > 0),
    CONSTRAINT chk_merchant_fee_payments_method CHECK (payment_method IN ('CASH', 'TRANSFER_QR'))
);

-- 3. Indexes for Dashboard (cash-basis paid_at queries) and Monthly Fees
CREATE INDEX idx_orders_store_paid_at
    ON orders (store_id, paid_at DESC)
    WHERE paid_at IS NOT NULL;

CREATE INDEX idx_merchant_fee_payments_store_period
    ON merchant_fee_payments (store_id, billing_period);

CREATE INDEX idx_merchant_fee_payments_store_paid_at
    ON merchant_fee_payments (store_id, paid_at DESC);
