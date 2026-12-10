# core-database-schema Specification

## Purpose
Define el esquema relacional multi-tenant lógico de PostgreSQL 16 gestionado estrictamente por Flyway (`V1__init_core_schema.sql`), las restricciones defensivas de integridad y concurrencia optimista (`@Version`), los índices compuestos liderados por `store_id` y la inicialización idempotente de datos semilla (`DataSeeder`).

## Requirements

### Requirement: Flyway V1 Multi-Tenant Logical Schema
El sistema MUST gestionar la evolución del esquema de base de datos en PostgreSQL 16 exclusivamente mediante migraciones SQL de Flyway ubicadas en `src/main/resources/db/migration`, con `spring.jpa.hibernate.ddl-auto=validate` y `spring.jpa.open-in-view=false`. La migración inicial `V1__init_core_schema.sql` SHALL crear todas las tablas fundacionales con aislamiento multi-tenant lógico basado en `store_id` (`UUID`), claves primarias `UUID`, montos monetarios en `NUMERIC(12,2)` y marcas de tiempo en `TIMESTAMPTZ NOT NULL DEFAULT NOW()`.

Las tablas creadas en `V1__init_core_schema.sql` MUST ser:
1. `stores`: `id UUID PK`, `name VARCHAR(150) NOT NULL`, `slug VARCHAR(100) NOT NULL UNIQUE`, `operational_mode VARCHAR(30) NOT NULL DEFAULT 'ONLINE_OPEN'`, `settings JSONB NOT NULL DEFAULT '{}'::jsonb`, `created_at TIMESTAMPTZ`, `updated_at TIMESTAMPTZ`.
2. `users`: `id UUID PK`, `email VARCHAR(255) NOT NULL UNIQUE`, `password_hash VARCHAR(255) NOT NULL`, `role VARCHAR(30) NOT NULL`, `default_store_id UUID REFERENCES stores(id)` (nullable), `is_active BOOLEAN NOT NULL DEFAULT TRUE`, `created_at TIMESTAMPTZ`, `updated_at TIMESTAMPTZ`.
3. `merchants`: `id UUID PK`, `user_id UUID REFERENCES users(id)` (nullable, unique), `display_name VARCHAR(150) NOT NULL`, `contact_phone VARCHAR(50)`, `contact_email VARCHAR(255)`, `notes TEXT`, `created_at TIMESTAMPTZ`, `updated_at TIMESTAMPTZ`.
4. `store_merchants`: `id UUID PK`, `store_id UUID NOT NULL REFERENCES stores(id)`, `merchant_id UUID NOT NULL REFERENCES merchants(id)`, `commission_percentage NUMERIC(5,2) NOT NULL DEFAULT 0.00`, `monthly_rent_amount NUMERIC(12,2) NOT NULL DEFAULT 0.00`, `plan_tier VARCHAR(30) NOT NULL DEFAULT 'FREE'`, `is_active BOOLEAN NOT NULL DEFAULT TRUE`, `created_at TIMESTAMPTZ`, `updated_at TIMESTAMPTZ`, con restricción `UNIQUE (store_id, merchant_id)`.
5. `categories`: `id UUID PK`, `store_id UUID NOT NULL REFERENCES stores(id)`, `name VARCHAR(120) NOT NULL`, `slug VARCHAR(120) NOT NULL`, `is_active BOOLEAN NOT NULL DEFAULT TRUE`, `created_at TIMESTAMPTZ`, `updated_at TIMESTAMPTZ`, con restricción `UNIQUE (store_id, slug)`.
6. `products`: `id UUID PK`, `store_id UUID NOT NULL REFERENCES stores(id)`, `merchant_id UUID NOT NULL REFERENCES merchants(id)`, `category_id UUID REFERENCES categories(id)`, `sku VARCHAR(80) NOT NULL`, `name VARCHAR(200) NOT NULL`, `description TEXT`, `unit_price NUMERIC(12,2) NOT NULL`, `initial_quantity INTEGER NOT NULL DEFAULT 0`, `stock_available INTEGER NOT NULL DEFAULT 0`, `stock_reserved INTEGER NOT NULL DEFAULT 0`, `channel_visibility VARCHAR(30) NOT NULL DEFAULT 'BOTH'`, `image_url TEXT`, `image_status VARCHAR(30) NOT NULL DEFAULT 'NONE'`, `is_active BOOLEAN NOT NULL DEFAULT TRUE`, `version BIGINT NOT NULL DEFAULT 0`, `created_at TIMESTAMPTZ`, `updated_at TIMESTAMPTZ`, con restricción `UNIQUE (store_id, sku)`.
7. `shipping_zones`: `id UUID PK`, `store_id UUID NOT NULL REFERENCES stores(id)`, `name VARCHAR(120) NOT NULL`, `price NUMERIC(12,2) NOT NULL`, `is_active BOOLEAN NOT NULL DEFAULT TRUE`, `created_at TIMESTAMPTZ`, `updated_at TIMESTAMPTZ`.
8. `orders`: `id UUID PK`, `store_id UUID NOT NULL REFERENCES stores(id)`, `order_number VARCHAR(50) NOT NULL`, `channel VARCHAR(30) NOT NULL`, `status VARCHAR(30) NOT NULL`, `payment_method VARCHAR(30)`, `fulfillment_type VARCHAR(30) NOT NULL`, `shipping_zone_id UUID REFERENCES shipping_zones(id)`, `customer_name VARCHAR(150)`, `customer_phone VARCHAR(50)`, `customer_email VARCHAR(255)`, `customer_instagram VARCHAR(100)`, `shipping_address JSONB`, `subtotal_amount NUMERIC(12,2) NOT NULL`, `shipping_amount NUMERIC(12,2) NOT NULL DEFAULT 0.00`, `discount_amount NUMERIC(12,2) NOT NULL DEFAULT 0.00`, `total_amount NUMERIC(12,2) NOT NULL`, `reservation_expires_at TIMESTAMPTZ`, `notes TEXT`, `created_at TIMESTAMPTZ`, `updated_at TIMESTAMPTZ`, con restricción `UNIQUE (store_id, order_number)`.
9. `order_items`: `id UUID PK`, `order_id UUID NOT NULL REFERENCES orders(id) ON DELETE CASCADE`, `product_id UUID NOT NULL REFERENCES products(id)`, `merchant_id UUID NOT NULL REFERENCES merchants(id)`, `product_name_snapshot VARCHAR(200) NOT NULL`, `sku_snapshot VARCHAR(80) NOT NULL`, `quantity INTEGER NOT NULL`, `unit_price_snapshot NUMERIC(12,2) NOT NULL`, `commission_percentage_snapshot NUMERIC(5,2) NOT NULL DEFAULT 0.00`, `subtotal_amount NUMERIC(12,2) NOT NULL`, `merchant_earning_amount NUMERIC(12,2) NOT NULL`, `store_commission_amount NUMERIC(12,2) NOT NULL`, `created_at TIMESTAMPTZ`.
10. `merchant_ledger_entries`: `id UUID PK`, `store_id UUID NOT NULL REFERENCES stores(id)`, `merchant_id UUID NOT NULL REFERENCES merchants(id)`, `order_id UUID REFERENCES orders(id)`, `entry_type VARCHAR(30) NOT NULL`, `amount NUMERIC(12,2) NOT NULL`, `description TEXT NOT NULL`, `created_by_user_id UUID REFERENCES users(id)`, `created_at TIMESTAMPTZ`.

#### Scenario: Aplicacion exitosa de migracion V1 y validacion de Hibernate al iniciar
- **WHEN** la aplicación Spring Boot inicia conectada a una instancia limpia de PostgreSQL 16
- **THEN** Flyway ejecuta `V1__init_core_schema.sql` sin errores y Hibernate valida que todas las entidades JPA coinciden exactamente con el esquema SQL (`ddl-auto=validate`)

### Requirement: Defensive Database Constraints and Optimistic Locking
El esquema SQL y las entidades JPA MUST garantizar a nivel de motor PostgreSQL y de persistencia que no existan valores de stock o precios inválidos ni condiciones de carrera silenciosas en inventario:
- `products` MUST incluir `CHECK (stock_available >= 0 AND stock_reserved >= 0 AND initial_quantity >= 0)` y `CHECK (unit_price >= 0)`.
- `products.version` MUST estar mapeado con `@Version` (`Long`) en la entidad JPA `Product` para control de concurrencia optimista.
- `merchant_ledger_entries` MUST incluir `CHECK (amount <> 0)` bajo la convención de monto con signo (`SALE_CREDIT > 0`, `PAYOUT_DEBIT < 0`).
- Todas las entidades JPA MUST utilizar `@Getter`, `@Setter` y `@NoArgsConstructor` de Lombok (prohibido el uso de `@Data`) y mapear columnas `TIMESTAMPTZ` a `java.time.Instant` y montos a `java.math.BigDecimal`.

#### Scenario: Rechazo a nivel base de datos de stock negativo en productos
- **WHEN** una operación intenta persistir o actualizar un registro en `products` con `stock_available < 0`, `stock_reserved < 0`, `initial_quantity < 0` o `unit_price < 0`
- **THEN** PostgreSQL aborta la sentencia violando el `CHECK` constraint correspondiente

#### Scenario: Rechazo de asiento contable con monto cero
- **WHEN** una operación intenta insertar un registro en `merchant_ledger_entries` con `amount = 0.00`
- **THEN** PostgreSQL rechaza la inserción violando el constraint `chk_ledger_amount_nonzero`

#### Scenario: Conflicto de concurrencia optimista al actualizar un producto simultaneamente
- **WHEN** dos transacciones concurrentes leen la misma versión `version` de un `Product` y ambas intentan actualizarlo
- **THEN** la primera transacción incrementa `version` y confirma el cambio, mientras que la segunda falla con `ObjectOptimisticLockingFailureException`

### Requirement: Multi-Tenant Composite Indexes and Partial Reservation Index
La migración `V1__init_core_schema.sql` MUST definir índices compuestos liderados por `store_id` para garantizar búsquedas eficientes por tienda, además de un índice parcial para expiración de reservas:
- `idx_products_store_catalog ON products (store_id, is_active, channel_visibility, category_id)`
- `idx_products_store_merchant ON products (store_id, merchant_id)`
- `idx_orders_store_status_created ON orders (store_id, status, created_at DESC)`
- `idx_orders_pending_expiration ON orders (status, reservation_expires_at) WHERE reservation_expires_at IS NOT NULL`
- `idx_order_items_order ON order_items (order_id)` y `idx_order_items_merchant ON order_items (merchant_id)`
- `idx_ledger_store_merchant_created ON merchant_ledger_entries (store_id, merchant_id, created_at DESC)`
- `idx_shipping_zones_store_active ON shipping_zones (store_id, is_active)`

#### Scenario: Existencia de indices multi-tenant en el catalogo de PostgreSQL
- **WHEN** se consulta `pg_indexes` tras ejecutar `V1__init_core_schema.sql`
- **THEN** todos los índices compuestos liderados por `store_id` y el índice parcial `idx_orders_pending_expiration` existen en el esquema `public`

### Requirement: Idempotent Initial Data Seeder
El sistema MUST proveer un `DataSeeder` (`ApplicationRunner`) habilitado condicionalmente mediante la propiedad `app.seeder.enabled` que, al ejecutarse, garantice de forma idempotente la existencia de:
1. La tienda por defecto `"Las Mili y Una"` con `slug = "las-mili-y-una"` y `operational_mode = ONLINE_OPEN`.
2. El usuario administrador inicial (`role = ADMIN`, `is_active = true`) cuyo email y password se leen de propiedades configurables por entorno (`app.seeder.admin-email`, `app.seeder.admin-password`), con hash generado por `BCryptPasswordEncoder` y `default_store_id` apuntando a la tienda `"Las Mili y Una"`.

#### Scenario: Ejecucion idempotente del DataSeeder en multiples reinicios
- **WHEN** la aplicación inicia con `app.seeder.enabled=true` dos o más veces consecutivas sobre la misma base de datos
- **THEN** el `DataSeeder` crea la tienda `"las-mili-y-una"` y el usuario Admin en el primer inicio y no duplica ni lanza errores de clave única en los reinicios posteriores

### Requirement: Flyway V2 Schema Evolution for Merchant SKU Prefix and Product Low Stock Threshold
El sistema MUST ejecutar la migración `V2__add_merchant_sku_prefix_and_product_threshold.sql` compatible con `ddl-auto=validate`, agregando en `store_merchants` las columnas `sku_prefix VARCHAR(20) NOT NULL` (`UNIQUE(store_id, sku_prefix)`) y `fee_due_day INTEGER` (`CHECK 1..31`), y en `products` la columna `low_stock_threshold INTEGER NOT NULL DEFAULT 2` (`CHECK >= 0`) más el índice `idx_products_store_public_created`.

#### Scenario: Aplicacion exitosa de migracion V2 y validacion de entidades JPA
- **WHEN** la aplicación Spring Boot inicia sobre una base de datos PostgreSQL 16 con `V1` aplicada
- **THEN** Flyway ejecuta `V2__add_merchant_sku_prefix_and_product_threshold.sql` sin errores y Hibernate valida que `StoreMerchant` y `Product` coinciden con el esquema (`ddl-auto=validate`)

#### Scenario: Rechazo de prefijo de SKU duplicado dentro de la misma tienda
- **WHEN** se intenta persistir dos registros en `store_merchants` con el mismo `store_id` y el mismo `sku_prefix` (por ejemplo, `"T3"`)
- **THEN** PostgreSQL rechaza la operación violando la restricción `uq_store_merchants_store_sku_prefix`

#### Scenario: Rechazo de fee_due_day fuera de rango o low_stock_threshold negativo
- **WHEN** se intenta persistir un `store_merchants` con `fee_due_day = 32` (o `0`) o un `products` con `low_stock_threshold = -1`
- **THEN** PostgreSQL aborta la sentencia violando el `CHECK` constraint correspondiente

### Requirement: Flyway V3 Schema Evolution for Shipping Patterns, MercadoPago Fields, Access Token, and Ledger Idempotency
El sistema MUST ejecutar `V3__add_checkout_shipping_patterns_and_mp_fields.sql` compatible con `ddl-auto=validate`, agregando `zip_code_patterns` y `priority` en `shipping_zones`, `whatsapp_phone` en `stores`, `mp_preference_id`, `mp_payment_id` (`UNIQUE(store_id, mp_payment_id)`), `public_access_token` y `paid_at` en `orders`, y el índice único parcial `uq_ledger_order_merchant_sale` en `merchant_ledger_entries`.

#### Scenario: Aplicacion exitosa de migracion V3 y validacion de Hibernate
- **WHEN** la aplicación Spring Boot inicia sobre una base de datos PostgreSQL 16 con `V1` y `V2` aplicadas
- **THEN** Flyway ejecuta `V3__add_checkout_shipping_patterns_and_mp_fields.sql` sin errores y Hibernate valida que `Store`, `ShippingZone`, `Order` y `MerchantLedgerEntry` coinciden exactamente con el esquema (`ddl-auto=validate`)

#### Scenario: Rechazo de mp_payment_id duplicado dentro de la misma tienda
- **WHEN** dos órdenes distintas de la misma tienda intentan persistir el mismo `mp_payment_id` no nulo
- **THEN** PostgreSQL rechaza la operación violando la restricción única `uq_orders_store_mp_payment_id`

#### Scenario: Rechazo de doble asiento SALE_CREDIT para la misma orden y emprendedor
- **WHEN** se intenta insertar un segundo registro en `merchant_ledger_entries` con el mismo `order_id` no nulo, el mismo `merchant_id` y `entry_type = 'SALE_CREDIT'`
- **THEN** PostgreSQL aborta la inserción violando el índice único parcial `uq_ledger_order_merchant_sale`

#### Scenario: Inicializacion del telefono de WhatsApp de la tienda por defecto en el DataSeeder
- **WHEN** el `DataSeeder` se ejecuta al iniciar la aplicación con `app.seeder.store-whatsapp-phone` configurado
- **THEN** la tienda por defecto `"las-mili-y-una"` queda persistida con su `whatsapp_phone` poblado de forma idempotente

### Requirement: Flyway V4 Schema Evolution for Ledger Sale Reversal and Order Channel Index
La migración `V4__add_ledger_sale_reversal_and_order_channel_index.sql` MUST ser compatible con `ddl-auto=validate`, habilitar `'SALE_REVERSAL'` en `chk_ledger_entry_type`, crear el índice único parcial `uq_ledger_order_merchant_reversal` y crear `idx_orders_store_channel_created` sobre `orders (store_id, channel, created_at DESC)`.

#### Scenario: Aplicacion exitosa de migracion V4 y validacion de Hibernate
- **WHEN** la aplicación Spring Boot inicia sobre una instancia de PostgreSQL 16 con `V1`, `V2` y `V3` aplicadas
- **THEN** Flyway ejecuta `V4__add_ledger_sale_reversal_and_order_channel_index.sql` sin errores y Hibernate valida las entidades JPA (`ddl-auto=validate`)

#### Scenario: Rechazo de doble contra-asiento SALE_REVERSAL para la misma orden y emprendedor
- **WHEN** se intenta insertar un segundo registro en `merchant_ledger_entries` con el mismo `order_id` no nulo, el mismo `merchant_id` y `entry_type = 'SALE_REVERSAL'`
- **THEN** PostgreSQL aborta la inserción violando el índice único parcial `uq_ledger_order_merchant_reversal`

#### Scenario: Existencia de indice compuesto por tienda y canal en orders
- **WHEN** se consulta `pg_indexes` sobre la tabla `orders` tras ejecutar `V4`
- **THEN** existe el índice `idx_orders_store_channel_created` cubriendo `(store_id, channel, created_at DESC)`

### Requirement: Flyway V5 Schema Evolution for Merchant Fee Payments and Ledger Idempotency
La migración `V5__add_merchant_fee_payments_and_ledger_idempotency.sql` MUST ser compatible con `ddl-auto=validate`, agregar `idempotency_key` nullable + `uq_ledger_store_merchant_idempotency` en `merchant_ledger_entries`, crear `merchant_fee_payments` (`UNIQUE(store_id, merchant_id, billing_period)`) y crear `idx_orders_store_paid_at`, `idx_merchant_fee_payments_store_period` e `idx_merchant_fee_payments_store_paid_at`.

#### Scenario: Aplicacion exitosa de migracion V5 y validacion de Hibernate
- **WHEN** la aplicación Spring Boot inicia sobre PostgreSQL 16 con `V1`–`V4` aplicadas
- **THEN** Flyway ejecuta `V5__add_merchant_fee_payments_and_ledger_idempotency.sql` sin errores y Hibernate valida todas las entidades JPA (`ddl-auto=validate`)

#### Scenario: Unicidad de idempotency_key por tienda y emprendedor en merchant_ledger_entries
- **WHEN** se intenta insertar dos asientos en `merchant_ledger_entries` con el mismo `(store_id, merchant_id, idempotency_key)` no nulo
- **THEN** PostgreSQL rechaza el segundo registro violando `uq_ledger_store_merchant_idempotency`

#### Scenario: Unicidad de cuota mensual por tienda, emprendedor y periodo en merchant_fee_payments
- **WHEN** se intenta registrar un segundo pago en `merchant_fee_payments` para el mismo `(store_id, merchant_id, billing_period)`
- **THEN** PostgreSQL rechaza la inserción violando la restricción única de período

### Requirement: Flyway V6 Schema Evolution for Merchant Public Profile Fields
La migración `V6__add_merchant_public_profile_fields.sql` MUST ser compatible con `ddl-auto=validate` y agregar en la tabla `merchants` las columnas opcionales (nullable) `public_bio TEXT`, `cover_image_url TEXT`, `location VARCHAR(120)` e `instagram_handle VARCHAR(100)`, sin alterar ni exponer la columna interna `notes`.

#### Scenario: Aplicacion limpia de la migracion V6 y validacion de Hibernate
- **WHEN** la aplicación arranca contra PostgreSQL 16 ejecutando todas las migraciones Flyway hasta `V6__add_merchant_public_profile_fields.sql`
- **THEN** la tabla `merchants` contiene las columnas `public_bio`, `cover_image_url`, `location` e `instagram_handle` admitiendo valores `NULL`, y `hibernate.ddl-auto=validate` completa sin errores
