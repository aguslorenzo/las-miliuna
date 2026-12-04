-- =============================================================================
-- V2__add_merchant_sku_prefix_and_product_threshold.sql
-- Las Mili y Una — Spec 1: Merchant SKU Prefix, Fee Due Day & Low Stock Threshold
-- =============================================================================

ALTER TABLE store_merchants
    ADD COLUMN sku_prefix VARCHAR(20) NOT NULL,
    ADD COLUMN fee_due_day INTEGER,
    ADD CONSTRAINT uq_store_merchants_store_sku_prefix UNIQUE (store_id, sku_prefix),
    ADD CONSTRAINT chk_store_merchants_fee_due_day CHECK (fee_due_day IS NULL OR (fee_due_day >= 1 AND fee_due_day <= 31));

ALTER TABLE products
    ADD COLUMN low_stock_threshold INTEGER NOT NULL DEFAULT 2,
    ADD CONSTRAINT chk_products_low_stock_threshold CHECK (low_stock_threshold >= 0);

CREATE INDEX idx_products_store_public_created
    ON products (store_id, is_active, created_at DESC);
