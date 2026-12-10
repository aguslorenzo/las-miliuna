# merchant-monthly-fee-tracking Specification

## Purpose

Define el control mensual de cuotas de alquiler de espacio físico por emprendedor y período `YYYY-MM` en un carril contable independiente del saldo de ventas, incluyendo cálculo de vencimientos en zona horaria Argentina y registro único de cobros.

## Requirements

### Requirement: Monthly Space Fee Status Listing
`GET /api/v1/admin/fees?period=YYYY-MM` (`ROLE_ADMIN`, default mes actual AR) MUST listar todos los emprendedores activos con `monthly_rent_amount > 0` más cualquier emprendedor (aunque esté inactivo) con pago registrado en ese período, incluyendo `contactPhone` (nullable), calculando `effectiveDueDay = Math.min(feeDueDay != null ? feeDueDay : 10, period.lengthOfMonth())` en horario Argentina y estado `PAID`, `OVERDUE` o `PENDING`.

#### Scenario: Listado de cuotas con clamp de fin de mes en febrero y estados PAID, OVERDUE y PENDING
- **WHEN** un administrador consulta `GET /api/v1/admin/fees?period=2026-02` para emprendedores con `feeDueDay = 31` (uno pagado y otro impago)
- **THEN** el sistema ajusta la fecha de vencimiento a `2026-02-28`, marca `PAID` al emprendedor con cobro registrado y `OVERDUE` (o `PENDING` si aún no venció en AR) al impago

#### Scenario: Exposicion del telefono de contacto del emprendedor en el listado de cuotas
- **WHEN** un administrador consulta `GET /api/v1/admin/fees?period=2026-02` y existen emprendedores con y sin `contact_phone` registrado
- **THEN** cada elemento de la respuesta incluye `contactPhone` con el teléfono registrado o `null` si no posee teléfono

#### Scenario: Inclusion historica de emprendedor inactivo con pago registrado en el periodo
- **WHEN** un emprendedor que luego pasó a `is_active = false` tiene un pago registrado en `merchant_fee_payments` para `2026-11` y se consulta `GET /api/v1/admin/fees?period=2026-11`
- **THEN** la respuesta incluye al emprendedor con estado `PAID` y el monto snapshot efectivamente cobrado

### Requirement: Independent Monthly Fee Payment Registration
`POST /api/v1/admin/merchants/{merchantId}/fees/pay` (`ROLE_ADMIN`) MUST registrar el cobro en `merchant_fee_payments` (`billingPeriod` `YYYY-MM`, `amount > 0`, `paymentMethod` en `CASH` o `TRANSFER_QR`, `notes` opcional, `created_by_user_id`) sin insertar asientos en `merchant_ledger_entries`, respondiendo `HTTP 409 Conflict` ante intentos duplicados para el mismo período.

#### Scenario: Registro exitoso de pago de cuota mensual sin impactar el ledger de ventas
- **WHEN** un administrador registra el pago de la cuota `2026-12` por `$25.000,00` con `paymentMethod = TRANSFER_QR` vía `POST /api/v1/admin/merchants/{merchantId}/fees/pay`
- **THEN** el sistema responde `HTTP 201 Created`, persiste el cobro en `merchant_fee_payments` con `created_by_user_id` y deja `merchant_ledger_entries` intacto

#### Scenario: Rechazo con HTTP 409 Conflict ante doble cobro de la misma cuota mensual
- **WHEN** un administrador intenta cobrar por segunda vez el `billingPeriod = 2026-12` para el mismo emprendedor y tienda
- **THEN** el sistema responde `HTTP 409 Conflict` (`ProblemDetail` en español) sin duplicar el registro
