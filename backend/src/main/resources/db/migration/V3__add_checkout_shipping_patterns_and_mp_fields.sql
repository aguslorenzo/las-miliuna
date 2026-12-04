-- =============================================================================
-- V3__add_checkout_shipping_patterns_and_mp_fields.sql
-- Las Mili y Una — Spec 2: Shipping Zone Patterns, Store WhatsApp Phone,
-- MercadoPago Order Fields, Public Access Token & Ledger Sale Credit Idempotency
-- =============================================================================

-- 1. Shipping Zones: zip code patterns & priority
ALTER TABLE shipping_zones
    ADD COLUMN zip_code_patterns TEXT NOT NULL DEFAULT '*',
    ADD COLUMN priority INTEGER NOT NULL DEFAULT 0;

-- 2. Stores: WhatsApp contact phone for post-checkout coordination
ALTER TABLE stores
    ADD COLUMN whatsapp_phone VARCHAR(50);

-- 3. Orders: MercadoPago identifiers, public access token & payment timestamp
ALTER TABLE orders
    ADD COLUMN mp_preference_id VARCHAR(100),
    ADD COLUMN mp_payment_id VARCHAR(100),
    ADD COLUMN public_access_token VARCHAR(64) NOT NULL DEFAULT '',
    ADD COLUMN paid_at TIMESTAMPTZ,
    ADD CONSTRAINT uq_orders_store_mp_payment_id UNIQUE (store_id, mp_payment_id);

-- 4. Merchant Ledger Entries: strict database-level idempotency per order & merchant
CREATE UNIQUE INDEX uq_ledger_order_merchant_sale
    ON merchant_ledger_entries (order_id, merchant_id, entry_type)
    WHERE order_id IS NOT NULL AND entry_type = 'SALE_CREDIT';
