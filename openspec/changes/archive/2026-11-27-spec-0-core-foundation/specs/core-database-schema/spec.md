# Spec: Core Database Schema (`core-database-schema`)

## ADDED Requirements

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
