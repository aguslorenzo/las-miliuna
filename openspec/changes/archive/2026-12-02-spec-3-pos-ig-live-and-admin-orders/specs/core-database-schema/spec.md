# Spec Delta

## ADDED Requirements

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
