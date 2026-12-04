-- =============================================================================
-- V1__init_core_schema.sql
-- Las Mili y Una — Spec 0: Core Foundation & Logical Multi-Tenant Schema
-- =============================================================================

-- 1. STORES (Root Tenant)
CREATE TABLE stores (
    id               UUID PRIMARY KEY,
    name             VARCHAR(150) NOT NULL,
    slug             VARCHAR(100) NOT NULL UNIQUE,
    operational_mode VARCHAR(30)  NOT NULL DEFAULT 'ONLINE_OPEN',
    settings         JSONB        NOT NULL DEFAULT '{}'::jsonb,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_stores_operational_mode CHECK (operational_mode IN ('ONLINE_OPEN', 'POS_OPEN_WEB_PAUSED'))
);

-- 2. USERS (Admin & Merchant Accounts)
CREATE TABLE users (
    id               UUID PRIMARY KEY,
    email            VARCHAR(255) NOT NULL UNIQUE,
    password_hash    VARCHAR(255) NOT NULL,
    role             VARCHAR(30)  NOT NULL,
    default_store_id UUID         REFERENCES stores(id) ON DELETE SET NULL,
    is_active        BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_users_role CHECK (role IN ('ADMIN', 'MERCHANT'))
);

-- 3. MERCHANTS (Global Entrepreneur Profile)
CREATE TABLE merchants (
    id            UUID PRIMARY KEY,
    user_id       UUID          UNIQUE REFERENCES users(id) ON DELETE SET NULL,
    display_name  VARCHAR(150) NOT NULL,
    contact_phone VARCHAR(50),
    contact_email VARCHAR(255),
    notes         TEXT,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

-- 4. STORE_MERCHANTS (Commercial Relationship per Store)
CREATE TABLE store_merchants (
    id                    UUID           PRIMARY KEY,
    store_id              UUID           NOT NULL REFERENCES stores(id) ON DELETE CASCADE,
    merchant_id           UUID           NOT NULL REFERENCES merchants(id) ON DELETE CASCADE,
    commission_percentage NUMERIC(5, 2)  NOT NULL DEFAULT 0.00,
    monthly_rent_amount   NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    plan_tier             VARCHAR(30)    NOT NULL DEFAULT 'FREE',
    is_active             BOOLEAN        NOT NULL DEFAULT TRUE,
    created_at            TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    updated_at            TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_store_merchants_store_merchant UNIQUE (store_id, merchant_id),
    CONSTRAINT chk_store_merchants_commission CHECK (commission_percentage >= 0 AND commission_percentage <= 100),
    CONSTRAINT chk_store_merchants_rent CHECK (monthly_rent_amount >= 0),
    CONSTRAINT chk_store_merchants_plan_tier CHECK (plan_tier IN ('FREE', 'PRO'))
);

-- 5. CATEGORIES (Store-Scoped Product Categories)
CREATE TABLE categories (
    id         UUID         PRIMARY KEY,
    store_id   UUID         NOT NULL REFERENCES stores(id) ON DELETE CASCADE,
    name       VARCHAR(120) NOT NULL,
    slug       VARCHAR(120) NOT NULL,
    is_active  BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_categories_store_slug UNIQUE (store_id, slug)
);

-- 6. PRODUCTS (Inventory with Optimistic Locking & Defensive Constraints)
CREATE TABLE products (
    id                 UUID           PRIMARY KEY,
    store_id           UUID           NOT NULL REFERENCES stores(id) ON DELETE CASCADE,
    merchant_id        UUID           NOT NULL REFERENCES merchants(id) ON DELETE RESTRICT,
    category_id        UUID           REFERENCES categories(id) ON DELETE SET NULL,
    sku                VARCHAR(80)    NOT NULL,
    name               VARCHAR(200)   NOT NULL,
    description        TEXT,
    unit_price         NUMERIC(12, 2) NOT NULL,
    initial_quantity   INTEGER        NOT NULL DEFAULT 0,
    stock_available    INTEGER        NOT NULL DEFAULT 0,
    stock_reserved     INTEGER        NOT NULL DEFAULT 0,
    channel_visibility VARCHAR(30)    NOT NULL DEFAULT 'BOTH',
    image_url          TEXT,
    image_status       VARCHAR(30)    NOT NULL DEFAULT 'NONE',
    is_active          BOOLEAN        NOT NULL DEFAULT TRUE,
    version            BIGINT         NOT NULL DEFAULT 0,
    created_at         TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    updated_at         TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_products_store_sku UNIQUE (store_id, sku),
    CONSTRAINT chk_products_stock CHECK (stock_available >= 0 AND stock_reserved >= 0 AND initial_quantity >= 0),
    CONSTRAINT chk_products_price CHECK (unit_price >= 0),
    CONSTRAINT chk_products_channel_visibility CHECK (channel_visibility IN ('BOTH', 'POS_ONLY', 'WEB_ONLY')),
    CONSTRAINT chk_products_image_status CHECK (image_status IN ('NONE', 'PENDING_APPROVAL', 'APPROVED'))
);

-- 7. SHIPPING_ZONES (Store-Scoped Delivery Zones)
CREATE TABLE shipping_zones (
    id         UUID           PRIMARY KEY,
    store_id   UUID           NOT NULL REFERENCES stores(id) ON DELETE CASCADE,
    name       VARCHAR(120)   NOT NULL,
    price      NUMERIC(12, 2) NOT NULL,
    is_active  BOOLEAN        NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_shipping_zones_price CHECK (price >= 0)
);

-- 8. ORDERS (Omnichannel Orders: POS, Web, IG Live)
CREATE TABLE orders (
    id                     UUID           PRIMARY KEY,
    store_id               UUID           NOT NULL REFERENCES stores(id) ON DELETE CASCADE,
    order_number           VARCHAR(50)    NOT NULL,
    channel                VARCHAR(30)    NOT NULL,
    status                 VARCHAR(30)    NOT NULL,
    payment_method         VARCHAR(30),
    fulfillment_type       VARCHAR(30)    NOT NULL,
    shipping_zone_id       UUID           REFERENCES shipping_zones(id) ON DELETE SET NULL,
    customer_name          VARCHAR(150),
    customer_phone         VARCHAR(50),
    customer_email         VARCHAR(255),
    customer_instagram     VARCHAR(100),
    shipping_address       JSONB,
    subtotal_amount        NUMERIC(12, 2) NOT NULL,
    shipping_amount        NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    discount_amount        NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    total_amount           NUMERIC(12, 2) NOT NULL,
    reservation_expires_at TIMESTAMPTZ,
    notes                  TEXT,
    created_at             TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    updated_at             TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_orders_store_order_number UNIQUE (store_id, order_number),
    CONSTRAINT chk_orders_amounts CHECK (subtotal_amount >= 0 AND shipping_amount >= 0 AND discount_amount >= 0 AND total_amount >= 0)
);

-- 9. ORDER_ITEMS (Immutable Line Item Snapshots)
CREATE TABLE order_items (
    id                             UUID           PRIMARY KEY,
    order_id                       UUID           NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
    product_id                     UUID           NOT NULL REFERENCES products(id) ON DELETE RESTRICT,
    merchant_id                    UUID           NOT NULL REFERENCES merchants(id) ON DELETE RESTRICT,
    product_name_snapshot          VARCHAR(200)   NOT NULL,
    sku_snapshot                   VARCHAR(80)    NOT NULL,
    quantity                       INTEGER        NOT NULL,
    unit_price_snapshot            NUMERIC(12, 2) NOT NULL,
    commission_percentage_snapshot NUMERIC(5, 2)  NOT NULL DEFAULT 0.00,
    subtotal_amount                NUMERIC(12, 2) NOT NULL,
    merchant_earning_amount        NUMERIC(12, 2) NOT NULL,
    store_commission_amount        NUMERIC(12, 2) NOT NULL,
    created_at                     TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_order_items_quantity CHECK (quantity > 0),
    CONSTRAINT chk_order_items_amounts CHECK (unit_price_snapshot >= 0 AND subtotal_amount >= 0 AND merchant_earning_amount >= 0 AND store_commission_amount >= 0)
);

-- 10. MERCHANT_LEDGER_ENTRIES (Immutable Double-Sign Ledger: SALE_CREDIT > 0, PAYOUT_DEBIT < 0)
CREATE TABLE merchant_ledger_entries (
    id                 UUID           PRIMARY KEY,
    store_id           UUID           NOT NULL REFERENCES stores(id) ON DELETE CASCADE,
    merchant_id        UUID           NOT NULL REFERENCES merchants(id) ON DELETE RESTRICT,
    order_id           UUID           REFERENCES orders(id) ON DELETE SET NULL,
    entry_type         VARCHAR(30)    NOT NULL,
    amount             NUMERIC(12, 2) NOT NULL,
    description        TEXT           NOT NULL,
    created_by_user_id UUID           REFERENCES users(id) ON DELETE SET NULL,
    created_at         TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_ledger_amount_nonzero CHECK (amount <> 0),
    CONSTRAINT chk_ledger_entry_type CHECK (entry_type IN ('SALE_CREDIT', 'PAYOUT_DEBIT', 'MANUAL_ADJUSTMENT'))
);

-- =============================================================================
-- MULTI-TENANT COMPOSITE INDEXES & PARTIAL INDEXES
-- =============================================================================

CREATE INDEX idx_products_store_catalog
    ON products (store_id, is_active, channel_visibility, category_id);

CREATE INDEX idx_products_store_merchant
    ON products (store_id, merchant_id);

CREATE INDEX idx_orders_store_status_created
    ON orders (store_id, status, created_at DESC);

CREATE INDEX idx_orders_pending_expiration
    ON orders (status, reservation_expires_at)
    WHERE reservation_expires_at IS NOT NULL;

CREATE INDEX idx_order_items_order
    ON order_items (order_id);

CREATE INDEX idx_order_items_merchant
    ON order_items (merchant_id);

CREATE INDEX idx_ledger_store_merchant_created
    ON merchant_ledger_entries (store_id, merchant_id, created_at DESC);

CREATE INDEX idx_shipping_zones_store_active
    ON shipping_zones (store_id, is_active);
