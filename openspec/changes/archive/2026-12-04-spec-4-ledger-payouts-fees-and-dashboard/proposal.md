# Proposal

## Why

Con el catálogo (Spec 1), e-commerce con MercadoPago (Spec 2) y la operación diaria de caja POS y reservas IG Live (Spec 3) ya implementados, la tienda necesita cerrar el ciclo financiero y de gestión administrativa: conocer el saldo exacto adeudado a cada emprendedor, registrar liquidaciones y ajustes auditados, controlar las cuotas mensuales de alquiler en un carril independiente y visualizar métricas de negocio y alertas operativas reales en horario de Argentina.

## What Changes

- **Migración Flyway `V5` y soporte de concurrencia:**
  - `V5__add_merchant_fee_payments_and_ledger_idempotency.sql`: agrega `idempotency_key VARCHAR(100)` nullable + índice único parcial `uq_ledger_store_merchant_idempotency` en `merchant_ledger_entries` (sin agregar `FEE_DEDUCTION`), crea la tabla `merchant_fee_payments` (`UNIQUE (store_id, merchant_id, billing_period)`, `payment_method IN ('CASH', 'TRANSFER_QR')`, sin FK al ledger) y agrega los índices `idx_orders_store_paid_at`, `idx_merchant_fee_payments_store_period` e `idx_merchant_fee_payments_store_paid_at`.
  - Agrega `StoreMerchantRepository.findByStoreIdAndMerchantIdForUpdate` (`PESSIMISTIC_WRITE`) para serializar mutaciones financieras por emprendedor sin bloquear el resto de la tienda.
- **Cuenta Corriente de Emprendedores, Liquidaciones y Exportación CSV (`/api/v1/admin/**`, `ROLE_ADMIN`):**
  - `GET /api/v1/admin/ledger/balances`: saldos consolidados por emprendedor (`currentBalance`, acreditado del mes AR actual, total liquidado `PAYOUT_DEBIT` y `lastPayoutAt`).
  - `GET /api/v1/admin/merchants/{merchantId}/ledger`: extracto paginado filtrable por `entryType` y rango `from`/`to` (`LocalDate` en `America/Argentina/Buenos_Aires`) + `currentBalance`.
  - `POST /api/v1/admin/merchants/{merchantId}/ledger/payouts`: registro de `PAYOUT_DEBIT` negativo con lock pesimista, `idempotencyKey` opcional, bloqueo de sobre-giro (`409 Conflict` si `amount > currentBalance`) y `created_by_user_id`.
  - `POST /api/v1/admin/merchants/{merchantId}/ledger/adjustments`: registro de `MANUAL_ADJUSTMENT` (`amount != 0`, `reason` obligatorio) con lock pesimista, `idempotencyKey` opcional y `created_by_user_id`.
  - `GET /api/v1/admin/merchants/{merchantId}/ledger/export`: exportación CSV UTF-8 con BOM (`commons-csv`) filtrable por `from`/`to` en horario Argentina.
  - Servicios de consulta y exportación diseñados con métodos explícitos `(UUID storeId, UUID merchantId, ...)` para futura reutilización en Spec 5 (`ROLE_MERCHANT`).
- **Control de Cuotas Mensuales de Alquiler (carril 100% independiente del ledger):**
  - `GET /api/v1/admin/fees?period=YYYY-MM`: lista emprendedores activos con `monthly_rent_amount > 0` más cualquier emprendedor (incluso inactivo) con pago registrado para ese período, calculando vencimiento con clamp de fin de mes (`Math.min(feeDueDay, lengthOfMonth)`) en horario Argentina y estado `PAID` / `OVERDUE` / `PENDING`.
  - `POST /api/v1/admin/merchants/{merchantId}/fees/pay`: registra el cobro (`CASH` o `TRANSFER_QR`, `amount > 0`, snapshot del monto, `created_by_user_id`) sin tocar `merchant_ledger_entries`, respondiendo `409 Conflict` ante duplicados.
- **Dashboard de Métricas y Alertas Operativas (`/api/v1/admin/dashboard/**`, `ROLE_ADMIN`):**
  - `GET /api/v1/admin/dashboard/summary`: métricas percibidas por `paid_at` en rango AR (`from <= to`, máx. 366 días), estados `PAID`, `PAID_PENDING_DISPATCH`, `READY_FOR_PICKUP`, `SHIPPED`, `COMPLETED`; facturación bruta, cantidad de órdenes, ticket promedio (`HALF_UP`), desgloses por canal y método de pago, ingresos propios de tienda (comisiones + cuotas cobradas en el rango), serie diaria continua rellena con `0.00` y alertas operativas en tiempo real.
  - `GET /api/v1/admin/dashboard/rankings`: ranking de emprendedores por volumen de ventas y top productos por unidades/facturación en el período.

**Fuera de alcance:** Portal de autogestión de emprendedores (`/api/v1/merchant/**`, `ROLE_MERCHANT`), reservado para el Spec 5.

## Capabilities

### New Capabilities
- `merchant-ledger-and-payouts`: Consulta de saldos consolidados, extracto paginado, liquidaciones con control de sobre-giro e idempotencia, ajustes manuales auditados y exportación CSV UTF-8 con BOM por emprendedor.
- `merchant-monthly-fee-tracking`: Seguimiento de cuotas mensuales de alquiler de espacio por período `YYYY-MM` y registro de cobros independientes del saldo de ventas.
- `admin-financial-dashboard-and-alerts`: Resumen financiero percibido por período en zona horaria Argentina con serie diaria continua, ingresos de tienda, alertas operativas en tiempo real y rankings de emprendedores y productos.

### Modified Capabilities
- `core-database-schema`: Agrega la migración Flyway `V5__add_merchant_fee_payments_and_ledger_idempotency.sql` con `idempotency_key` en `merchant_ledger_entries`, la tabla `merchant_fee_payments` y los índices para dashboard y cuotas.

## Impact

- **Base de datos:** Nueva migración Flyway `V5__add_merchant_fee_payments_and_ledger_idempotency.sql` (compatible con `ddl-auto=validate`).
- **Módulos backend afectados:** `merchant.domain` (`StoreMerchantRepository`), `ledger` (`domain`, `service`, `api`, `api.dto`, nueva entidad `MerchantFeePayment` o módulo `fee` / `ledger` cohesivo) y nuevo paquete `dashboard` (`api`, `api.dto`, `service`) + queries agregadas en `order` / `catalog` / `ledger`.
- **APIs expuestas:** `GET /api/v1/admin/ledger/balances`, `GET /api/v1/admin/merchants/{merchantId}/ledger`, `POST /api/v1/admin/merchants/{merchantId}/ledger/payouts`, `POST /api/v1/admin/merchants/{merchantId}/ledger/adjustments`, `GET /api/v1/admin/merchants/{merchantId}/ledger/export`, `GET /api/v1/admin/fees`, `POST /api/v1/admin/merchants/{merchantId}/fees/pay`, `GET /api/v1/admin/dashboard/summary`, `GET /api/v1/admin/dashboard/rankings`.
- **Testing:** Nuevos tests de integración con Testcontainers (`postgres:16-alpine`) + regresión completa de Specs 0–4 vía `./gradlew test`.
