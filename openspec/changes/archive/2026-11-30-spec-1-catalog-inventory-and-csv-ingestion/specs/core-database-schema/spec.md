# core-database-schema Spec Delta

## ADDED Requirements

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
