-- =============================================================================
-- V4__add_ledger_sale_reversal_and_order_channel_index.sql
-- Las Mili y Una — Spec 3: Ledger SALE_REVERSAL Idempotency & Order Channel Index
-- =============================================================================

-- 1. Merchant Ledger Entries: allow SALE_REVERSAL entry type
ALTER TABLE merchant_ledger_entries
    DROP CONSTRAINT chk_ledger_entry_type,
    ADD CONSTRAINT chk_ledger_entry_type CHECK (
        entry_type IN ('SALE_CREDIT', 'SALE_REVERSAL', 'PAYOUT_DEBIT', 'MANUAL_ADJUSTMENT')
    );

-- 2. Merchant Ledger Entries: strict database-level idempotency per order & merchant for reversals
CREATE UNIQUE INDEX uq_ledger_order_merchant_reversal
    ON merchant_ledger_entries (order_id, merchant_id, entry_type)
    WHERE order_id IS NOT NULL AND entry_type = 'SALE_REVERSAL';

-- 3. Orders: composite index for admin inbox filtering by store and channel
CREATE INDEX idx_orders_store_channel_created
    ON orders (store_id, channel, created_at DESC);
