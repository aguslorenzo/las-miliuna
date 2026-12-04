# admin-financial-dashboard-and-alerts Specification

## Purpose

Define el dashboard de métricas financieras percibidas por período en zona horaria Argentina, incluyendo serie diaria continua, desgloses por canal y método de pago, ingresos propios de la tienda, alertas operativas en tiempo real y rankings de emprendedores y productos.

## Requirements

### Requirement: Argentina Timezone Period Filtering and Revenue Order Eligibility
Los endpoints `/api/v1/admin/dashboard/summary` y `/api/v1/admin/dashboard/rankings` (`ROLE_ADMIN`) MUST aceptar `LocalDate from` y `to` opcionales (default: día 1 del mes actual AR hasta hoy AR), validar `from <= to` y máximo 366 días (`HTTP 400 Bad Request`), filtrar por rango UTC `[from AR 00:00, to+1 AR 00:00)` sobre `paid_at` y contabilizar únicamente órdenes en `PAID`, `PAID_PENDING_DISPATCH`, `READY_FOR_PICKUP`, `SHIPPED` o `COMPLETED`.

#### Scenario: Venta nocturna a las 22:30 AR se contabiliza en el dia correcto de Argentina
- **WHEN** existe una orden `COMPLETED` con `paid_at = 2026-12-01T01:30:00Z` (equivalente a `2026-11-30 22:30` en `America/Argentina/Buenos_Aires`)
- **THEN** la orden se contabiliza en `2026-11-30` (y en noviembre) y no aparece al consultar `from=2026-12-01&to=2026-12-01`

#### Scenario: Exclusion de ordenes anuladas, pendientes y conflictos de stock
- **WHEN** existen órdenes en estados `PENDING_PAYMENT`, `RESERVED_IG_LIVE`, `CANCELLED`, `EXPIRED` y `PAID_STOCK_CONFLICT` dentro del período
- **THEN** ninguna de esas órdenes suma a la facturación bruta, cantidad de órdenes, ticket promedio, comisiones ni rankings

#### Scenario: Rechazo de rango invalido o superior a 366 dias
- **WHEN** un administrador solicita el dashboard con `from > to` o un rango mayor a 366 días
- **THEN** el sistema responde `HTTP 400 Bad Request` (`ProblemDetail` en español)

### Requirement: Financial Summary, Continuous Daily Series, and Operational Alerts
`GET /api/v1/admin/dashboard/summary` MUST devolver facturación bruta (`COALESCE(..., 0)`), cantidad de órdenes, ticket promedio (`HALF_UP`, devolviendo `0.00` cuando `orderCount == 0`), desgloses por canal y pago, ingresos propios de tienda (comisiones + cuotas por `paid_at`), serie diaria continua rellena con `0.00` en `[from..to]` y alertas operativas en tiempo real (órdenes pendientes/conflicto/reservas vencidas, stock `RED`/`YELLOW`, deuda total a emprendedores calculada exclusivamente como `SUM(balance)` donde `balance > 0` agrupado por `merchant_id`, y cuotas del mes actual).

#### Scenario: Calculo completo del summary con serie diaria continua y alertas en tiempo real
- **WHEN** un administrador consulta `GET /api/v1/admin/dashboard/summary?from=2026-12-01&to=2026-12-03` existiendo ventas solo el `2026-12-01` y el `2026-12-03`, una cuota cobrada el `2026-12-02`, una orden en `PAID_STOCK_CONFLICT`, un emprendedor con saldo `+$50.000` y otro con saldo `-$10.000`
- **THEN** el sistema devuelve 3 puntos en la serie diaria con `0.00` para `2026-12-02`, suma comisiones + cuota en ingresos propios de la tienda, reporta deuda total a emprendedores de `$50.000` (sin compensar con el saldo negativo) e informa el conteo real de alertas operativas

### Requirement: Merchant and Product Sales Rankings
`GET /api/v1/admin/dashboard/rankings` MUST aceptar un query param `limit` opcional con valor por defecto `10` y devolver el ranking de emprendedores por volumen de ventas y el top de productos más vendidos (por unidades y facturación, con `COALESCE(..., 0)`) dentro del período AR usando el mismo criterio de órdenes cobradas y elegibles.

#### Scenario: Rankings de emprendedores y productos ordenados por volumen de ventas
- **WHEN** un administrador consulta `GET /api/v1/admin/dashboard/rankings?from=2026-12-01&to=2026-12-31&limit=5` en una tienda con múltiples ventas cobradas de distintos emprendedores y productos
- **THEN** el sistema responde `HTTP 200 OK` con hasta 5 emprendedores ordenados descendentemente por facturación y hasta 5 productos más vendidos con unidades y monto acumulado
