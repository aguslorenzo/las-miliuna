# Design

## Context

Ver [proposal.md](proposal.md) para la motivación y alcance. El backend ya cuenta con `V1`–`V4` (`StoreMerchant` con `monthly_rent_amount` y `fee_due_day`, `MerchantLedgerEntry` con `SALE_CREDIT`, `SALE_REVERSAL`, `PAYOUT_DEBIT` y `MANUAL_ADJUSTMENT`, `Order` con `paid_at`), `StoreContextResolver.resolveAdminUserId()`, `MerchantLedgerService` y `commons-csv` en Gradle.

Este diseño define la arquitectura para cuenta corriente, liquidaciones, control independiente de cuotas mensuales y dashboard analítico/operativo en `/api/v1/admin/**`.

## Goals / Non-Goals

**Goals:**
- Garantizar consistencia financiera e idempotencia ante doble clic o concurrencia en liquidaciones (`PAYOUT_DEBIT`), ajustes (`MANUAL_ADJUSTMENT`) y cobros de cuotas (`merchant_fee_payments`).
- Mantener el carril de cuotas mensuales 100% desacoplado de `merchant_ledger_entries`.
- Asegurar precisión calendario en `America/Argentina/Buenos_Aires` (UTC-3) tanto en filtros de período como en series diarias y cálculo de vencimientos (`fee_due_day`).
- Diseñar servicios de consulta y exportación del ledger con parámetros explícitos `(UUID storeId, UUID merchantId, ...)` listos para reutilizar en Spec 5 (`ROLE_MERCHANT`).

**Non-Goals:**
- Endpoints `/api/v1/merchant/**` (`ROLE_MERCHANT`), reservados para Spec 5.
- Descuento automático de cuotas desde el saldo de ventas (`FEE_DEDUCTION` descartado por definición de negocio).
- Integración con pasarelas bancarias externas para transferencias automáticas.

## Decisions

### 1. Migración Flyway `V5` y separación estricta de carriles contables
- **Decisión:** Crear `V5__add_merchant_fee_payments_and_ledger_idempotency.sql` con:
  - `ALTER TABLE merchant_ledger_entries ADD COLUMN idempotency_key VARCHAR(100);`
  - `CREATE UNIQUE INDEX uq_ledger_store_merchant_idempotency ON merchant_ledger_entries (store_id, merchant_id, idempotency_key) WHERE idempotency_key IS NOT NULL;`
  - Nueva tabla `merchant_fee_payments` (`id`, `store_id`, `merchant_id`, `billing_period VARCHAR(7)` con `CHECK` `YYYY-MM`, `amount NUMERIC(12,2) CHECK (amount > 0)`, `payment_method IN ('CASH', 'TRANSFER_QR')`, `paid_at TIMESTAMPTZ`, `notes`, `created_by_user_id`, `created_at`, `UNIQUE (store_id, merchant_id, billing_period)`), sin FK a `merchant_ledger_entries`.
  - Índices `idx_orders_store_paid_at (store_id, paid_at DESC) WHERE paid_at IS NOT NULL`, `idx_merchant_fee_payments_store_period (store_id, billing_period)` e `idx_merchant_fee_payments_store_paid_at (store_id, paid_at DESC)`.
- **Justificación:** Mantiene `chk_ledger_entry_type` limpio sin mezclar alquileres con ventas, registra un snapshot inmutable del monto cobrado de cada cuota ante futuros cambios de `monthly_rent_amount`, e indexa `orders.paid_at` para las consultas agregadas del dashboard.

### 2. Concurrencia, Idempotencia y Control de Sobre-giro en Cuenta Corriente
- **Decisión:** Agregar `StoreMerchantRepository.findByStoreIdAndMerchantIdForUpdate(storeId, merchantId)` (`@Lock(LockModeType.PESSIMISTIC_WRITE)`).
  - En `POST .../ledger/payouts` y `POST .../ledger/adjustments`:
    1. Adquirir el lock pesimista sobre `store_merchants` (serializa mutaciones solo para ese emprendedor; `404 Not Found` si no pertenece a la tienda).
    2. Si viene `idempotencyKey` no vacío, consultar `findByStoreIdAndMerchantIdAndIdempotencyKey`: si existe, devolver ese asiento existente (`200 OK` o `201 Created` — devolver `200 OK` o mantener respuesta consistente; en este diseño devolvemos el asiento existente sin crear duplicado) evitando doble egreso.
    3. En `payouts`, calcular `currentBalance = COALESCE(SUM(amount), 0)` y rechazar con `BusinessConflictException` (`409 Conflict`) si `amount > currentBalance`.
    4. Persistir el asiento inmutable (`PAYOUT_DEBIT` con `amount.negate()` o `MANUAL_ADJUSTMENT` con `amount != 0`) y `created_by_user_id = storeContextResolver.resolveAdminUserId()`.
- **Alternativa considerada:** Lock a nivel tabla o solo validación optimista sin `idempotency_key`.
- **Justificación:** El lock por fila de `store_merchants` no degrada concurrencia entre emprendedores, y `idempotency_key` blinda pagos parciales repetidos por doble clic.

### 3. Organización Modular y Reutilización para Spec 5
- **Paquete `ledger`** (`com.miliuna.api.ledger`):
  - `domain`: `MerchantLedgerEntry` (con `idempotencyKey`), `MerchantLedgerEntryRepository` (extendido con `JpaSpecificationExecutor` y queries agregadas), `MerchantLedgerSpecifications`, `MerchantFeePayment`, `FeePaymentMethod` (`CASH`, `TRANSFER_QR`), `FeeStatus` (`PAID`, `OVERDUE`, `PENDING`), `MerchantFeePaymentRepository`.
  - `service`:
    - `MerchantLedgerQueryService`: métodos explícitos `(UUID storeId, UUID merchantId, ...)` para `getMerchantStatement(storeId, merchantId, entryType, from, to, pageable)` y `getStoreBalances(storeId)` (incluyendo vía `LEFT JOIN` todos los emprendedores activos —incluso con saldo `$0.00`— más cualquier emprendedor inactivo cuyo `currentBalance != 0`).
    - `MerchantLedgerCsvService`: método explícito `exportMerchantLedgerCsv(UUID storeId, UUID merchantId, LocalDate from, LocalDate to)` usando `commons-csv` + UTF-8 BOM (`0xEF, 0xBB, 0xBF`), replicando el patrón de `MerchantCatalogCsvService`, con columna de fecha formateada en horario Argentina (`dd/MM/yyyy HH:mm`) y etiquetas en español por tipo (`Venta`, `Anulación`, `Pago / Liquidación`, `Ajuste manual`).
    - `MerchantLedgerService`: extiende el servicio existente de Spec 3 con `registerPayout` y `registerManualAdjustment`.
    - `MerchantFeeService`: `listFeesForPeriod(UUID storeId, YearMonth period)` y `payFee(UUID storeId, UUID merchantId, UUID actorUserId, PayMerchantFeeRequest request)`.
  - `api`: `AdminLedgerController` (`/api/v1/admin/ledger/**` y `/api/v1/admin/merchants/{merchantId}/ledger/**`) y `AdminFeeController` (`/api/v1/admin/fees` y `/api/v1/admin/merchants/{merchantId}/fees/pay`).
- **Paquete `dashboard`** (`com.miliuna.api.dashboard`):
  - `service.AdminDashboardService`: consultas de solo lectura (`@Transactional(readOnly = true)`) usando queries agregadas nativas/JPQL optimizadas con `COALESCE(..., 0)` (sin cargar entidades completas en memoria). El ticket promedio devuelve `0.00` cuando `orderCount == 0`. La deuda total a emprendedores se calcula estrictamente sumando los saldos positivos agrupados por emprendedor (`SUM(balance)` donde `balance > 0` por `merchant_id`, nunca `SUM(amount)` global).
  - `api.AdminDashboardController`: `GET /api/v1/admin/dashboard/summary` y `GET /api/v1/admin/dashboard/rankings` (con query param `limit`, default `10`).

### 4. Zona Horaria Argentina (`America/Argentina/Buenos_Aires`), Serie Continua y Criterio Percibido
- **Constante compartida:** `ZoneId AR_ZONE = ZoneId.of("America/Argentina/Buenos_Aires")`.
- **Conversión de período `[from..to]`:**
  - Default si faltan: `from = LocalDate.now(AR_ZONE).withDayOfMonth(1)`, `to = LocalDate.now(AR_ZONE)`.
  - Validaciones (`400 Bad Request`): `from.isAfter(to)` o `ChronoUnit.DAYS.between(from, to) >= 366` (máximo 366 días inclusivos, i.e., `daysCount > 366`).
  - Conversión sargable: `startInstant = from.atStartOfDay(AR_ZONE).toInstant()`, `endExclusiveInstant = to.plusDays(1).atStartOfDay(AR_ZONE).toInstant()`.
- **Órdenes elegibles (percibido por `paid_at`):** `status IN ('PAID', 'PAID_PENDING_DISPATCH', 'READY_FOR_PICKUP', 'SHIPPED', 'COMPLETED')` AND `paid_at >= :startInstant AND paid_at < :endExclusiveInstant`.
- **Serie diaria continua:** Query SQL agrupando por `CAST(o.paid_at AT TIME ZONE 'America/Argentina/Buenos_Aires' AS DATE)`, volcada a `Map<LocalDate, DailySalesPoint>` y rellenada en Java iterando `for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1))` con `0.00` y `0` órdenes para días sin ventas.
- **Cuotas mensuales (`GET /api/v1/admin/fees?period=YYYY-MM`):**
  - Unión de `store_merchants` activos con `monthly_rent_amount > 0` + todos los `merchant_id` presentes en `merchant_fee_payments` para `(storeId, billingPeriod)`.
  - Vencimiento: `LocalDate dueDate = period.atDay(Math.min(feeDueDay != null ? feeDueDay : 10, period.lengthOfMonth()))`.
  - Estado: `PAID` si existe pago; si no, `LocalDate.now(AR_ZONE).isAfter(dueDate) ? OVERDUE : PENDING`.

## Risks / Trade-offs

- **[Riesgo] Diferencia entre `idempotencyKey` repetido con distinto monto** → Mitigación: devolver el asiento ya persistido por `(storeId, merchantId, idempotencyKey)` (o documentar que la clave representa la operación única del cliente); a nivel DB el índice parcial impide cualquier duplicado.
- **[Riesgo] `paid_at` en `merchant_fee_payments` vs `billing_period` en ingresos del dashboard** → Mitigación: por definición cerrada, los ingresos de tienda en `summary` suman `merchant_fee_payments.amount` filtrando por `paid_at` dentro del rango AR (criterio percibido consistente con ventas), mientras que la alerta de cuotas del mes actual evalúa `billing_period = currentYearMonth(AR)`.
- **[Riesgo] `open-in-view: false` en queries del dashboard y ledger** → Mitigación: todos los servicios de consulta ejecutan dentro de `@Transactional(readOnly = true)` y proyectan directamente a DTOs/records.

## Migration Plan

1. Aplicar `V5__add_merchant_fee_payments_and_ledger_idempotency.sql` vía Flyway al iniciar la aplicación (totalmente aditiva y retrocompatible con `V1`–`V4`).
2. Rollback: al ser aditiva (columna nullable, tabla nueva e índices nuevos), un rollback de aplicación no afecta el funcionamiento de Specs 0–3.
