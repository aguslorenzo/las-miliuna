# ig-live-reservations-and-settlement Specification

## Purpose

Define la creación de reservas de piezas apartadas durante vivos de Instagram o conversaciones de WhatsApp con bloqueo de inventario en `stock_reserved` sin acreditación contable prematura, y su posterior confirmación de cobro con acreditación neta en cuenta corriente.

## Requirements

### Requirement: IG Live Reservation Creation and Stock Blocking
`POST /api/v1/admin/pos/reservations` (`ROLE_ADMIN`) MUST exigir `customerIgHandle` o `customerName`, bloquear productos por `id ASC` (`SELECT ... FOR UPDATE`), mover `quantity` de `stock_available` a `stock_reserved` y crear una orden `ONLINE_IG_LIVE` / `RESERVED_IG_LIVE` (`IGL-...`, `payment_method = null`, `reservationExpiresAt` opcional e informativo) sin acreditar el ledger.

#### Scenario: Reserva IG Live exitosa mueve stock a reservado sin impactar el ledger
- **WHEN** un administrador crea una reserva vía `POST /api/v1/admin/pos/reservations` con `customerIgHandle = "@camila.ok"` para un producto con `stockAvailable = 2` y `quantity = 1`
- **THEN** el sistema responde `HTTP 201 Created` con `orderNumber` prefijado `IGL-`, `channel = ONLINE_IG_LIVE`, `status = RESERVED_IG_LIVE`, `paymentMethod = null`, deja `stockAvailable = 1` y `stockReserved = 1`, y no inserta asientos en `merchant_ledger_entries`

#### Scenario: Rechazo de reserva sin identificacion de cliente
- **WHEN** un administrador envía `POST /api/v1/admin/pos/reservations` sin `customerIgHandle` ni `customerName`
- **THEN** el sistema rechaza la solicitud con `HTTP 400 Bad Request` (`ProblemDetail` en español)

#### Scenario: Aislamiento frente al scheduler de expiracion web
- **WHEN** una orden `RESERVED_IG_LIVE` tiene un `reservationExpiresAt` en el pasado y se ejecuta el job programado de expiración de reservas web
- **THEN** el scheduler ignora la orden `RESERVED_IG_LIVE`, conservando su estado y su `stock_reserved` intactos

### Requirement: IG Live Reservation Payment Confirmation
`POST /api/v1/admin/orders/{orderId}/confirm-payment` (`ROLE_ADMIN`) MUST bloquear orden y productos (`SELECT ... FOR UPDATE`), validar estado `RESERVED_IG_LIVE` y método (`CASH`, `CARD`, `TRANSFER_QR`), descontar `stock_reserved`, registrar `paid_at`, transicionar a `COMPLETED` (si `immediatePickup` con `STORE_PICKUP`) o `PAID_PENDING_DISPATCH` y acreditar `SALE_CREDIT` neto.

#### Scenario: Confirmacion de pago con retiro inmediato transiciona a COMPLETED
- **WHEN** un administrador confirma el cobro de una reserva `RESERVED_IG_LIVE` con `paymentMethod = TRANSFER_QR`, `fulfillmentType = STORE_PICKUP` e `immediatePickup = true`
- **THEN** la orden pasa a `COMPLETED` con `paidAt` poblado, `stock_reserved` se descuenta definitivamente y se inserta el asiento `SALE_CREDIT` neto con `created_by_user_id` del administrador

#### Scenario: Confirmacion de pago con envio o retiro posterior transiciona a PAID_PENDING_DISPATCH
- **WHEN** un administrador confirma el cobro de una reserva `RESERVED_IG_LIVE` con `paymentMethod = CASH`, `fulfillmentType = SHIPPING` e `immediatePickup = false`
- **THEN** la orden pasa a `PAID_PENDING_DISPATCH`, `stock_reserved` se descuenta definitivamente y se acredita `SALE_CREDIT` neto en `merchant_ledger_entries`

#### Scenario: Rechazo de confirmacion de pago sobre una orden que no esta en RESERVED_IG_LIVE
- **WHEN** un administrador invoca `POST /api/v1/admin/orders/{orderId}/confirm-payment` sobre una orden que ya está en `COMPLETED` o `CANCELLED`
- **THEN** el sistema responde `HTTP 409 Conflict` (`ProblemDetail` en español) sin alterar stock ni duplicar asientos contables
