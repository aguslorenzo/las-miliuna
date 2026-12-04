# merchant-ledger-and-payouts Specification

## Purpose

Define la consulta consolidada de saldos, extracto paginado y exportación CSV UTF-8 con BOM de la cuenta corriente de cada emprendedor, así como el registro atómico e idempotente de liquidaciones (`PAYOUT_DEBIT`) con control de sobre-giro y ajustes manuales (`MANUAL_ADJUSTMENT`).

## Requirements

### Requirement: Consolidated Merchant Ledger Balances
`GET /api/v1/admin/ledger/balances` (`ROLE_ADMIN`) MUST devolver el resumen financiero de los emprendedores de la tienda autenticada —incluyendo todos los emprendedores activos (incluso con saldo `$0.00` vía `LEFT JOIN`) y además cualquier emprendedor inactivo cuyo `currentBalance != 0`— con `currentBalance` (`SUM(amount)`), total acreditado en el mes calendario actual en horario Argentina, total liquidado (`PAYOUT_DEBIT`) y `lastPayoutAt`.

#### Scenario: Consulta de saldos consolidados por emprendedor
- **WHEN** un administrador consulta `GET /api/v1/admin/ledger/balances` en una tienda con emprendedores activos (con y sin movimientos) y un emprendedor inactivo con saldo pendiente distinto de `$0.00`
- **THEN** el sistema responde `HTTP 200 OK` incluyendo todos los emprendedores activos y al inactivo con saldo pendiente, omitiendo inactivos en `$0.00`, con el saldo neto exacto, el total acreditado del mes AR actual, el total pagado y la fecha del último pago por emprendedor

### Requirement: Paginated Merchant Ledger Statement and CSV Export
`GET /api/v1/admin/merchants/{merchantId}/ledger` (`ROLE_ADMIN`) MUST devolver el extracto paginado filtrable por `entryType` y `from`/`to` (`LocalDate` en `America/Argentina/Buenos_Aires`) junto con `currentBalance`. `GET /api/v1/admin/merchants/{merchantId}/ledger/export` MUST exportar el extracto del período como CSV UTF-8 con BOM listo para compartir, con fecha formateada en horario Argentina (`dd/MM/yyyy HH:mm`) y etiquetas en español para cada tipo de movimiento (`Venta`, `Anulación`, `Pago / Liquidación`, `Ajuste manual`).

#### Scenario: Extracto paginado filtrable por tipo y rango en horario Argentina
- **WHEN** un administrador consulta `GET /api/v1/admin/merchants/{merchantId}/ledger?entryType=SALE_CREDIT&from=2026-12-01&to=2026-12-31`
- **THEN** el sistema responde `HTTP 200 OK` con la página de movimientos coincidentes y el `currentBalance` actual del emprendedor

#### Scenario: Exportacion CSV UTF-8 con BOM del extracto de cuenta corriente
- **WHEN** un administrador consulta `GET /api/v1/admin/merchants/{merchantId}/ledger/export?from=2026-12-01&to=2026-12-31`
- **THEN** el sistema responde `HTTP 200 OK` con `Content-Type: text/csv; charset=UTF-8`, prefijo BOM (`0xEF 0xBB 0xBF`), fechas en formato `dd/MM/yyyy HH:mm` (horario Argentina) y etiquetas en español (`Venta`, `Anulación`, `Pago / Liquidación`, `Ajuste manual`)

### Requirement: Idempotent Merchant Payout Registration with Overdraft Protection
`POST /api/v1/admin/merchants/{merchantId}/ledger/payouts` (`ROLE_ADMIN`) MUST bloquear la fila `store_merchants` (`SELECT ... FOR UPDATE`), soportar `idempotencyKey` opcional devolviendo el asiento existente si ya fue procesado, rechazar con `HTTP 409 Conflict` si `amount > currentBalance`, e insertar un `PAYOUT_DEBIT` negativo auditado con `created_by_user_id`.

#### Scenario: Liquidacion exitosa reduce el saldo y registra created_by_user_id
- **WHEN** un administrador registra un payout de `$10.000,00` para un emprendedor con `currentBalance = $18.000,00` y `idempotencyKey = "pay-001"`
- **THEN** el sistema responde `HTTP 201 Created` insertando un `PAYOUT_DEBIT` con `amount = -10000.00` y `created_by_user_id` del administrador, dejando el saldo en `$8.000,00`

#### Scenario: Reintento con mismo idempotencyKey es idempotente y no duplica el egreso
- **WHEN** se reenvía `POST /api/v1/admin/merchants/{merchantId}/ledger/payouts` con el mismo `idempotencyKey = "pay-001"`
- **THEN** el sistema devuelve el asiento previamente registrado sin insertar una segunda fila ni alterar nuevamente el saldo

#### Scenario: Rechazo con HTTP 409 Conflict ante intento de sobre-giro
- **WHEN** un administrador intenta registrar un payout de `$20.000,00` cuando el emprendedor tiene `currentBalance = $8.000,00`
- **THEN** el sistema responde `HTTP 409 Conflict` (`ProblemDetail` en español) sin crear asientos

### Requirement: Idempotent Manual Ledger Adjustment Registration
`POST /api/v1/admin/merchants/{merchantId}/ledger/adjustments` (`ROLE_ADMIN`) MUST bloquear la fila `store_merchants` (`SELECT ... FOR UPDATE`), soportar `idempotencyKey` opcional, exigir `amount != 0` y `reason` obligatorio, e insertar un `MANUAL_ADJUSTMENT` con el signo indicado y `created_by_user_id`.

#### Scenario: Registro de ajuste manual positivo o negativo con motivo obligatorio
- **WHEN** un administrador envía `POST /api/v1/admin/merchants/{merchantId}/ledger/adjustments` con `amount = -1500.00`, `reason = "Compensación por cambio de pieza"` e `idempotencyKey = "adj-001"`
- **THEN** el sistema responde `HTTP 201 Created` persistiendo el `MANUAL_ADJUSTMENT` con `created_by_user_id` del administrador; si falta `reason` o `amount == 0`, responde `HTTP 400 Bad Request`
