# Spec Delta

## ADDED Requirements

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
