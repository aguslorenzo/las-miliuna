# admin-order-operations-and-reversals Specification

## Purpose

Define la bandeja operativa de órdenes para el panel Admin, el detalle completo por orden, las transiciones válidas del ciclo de entrega y resolución manual de conflictos de stock, y la cancelación/reversa atómica de reservas y ventas con contra-asientos contables inmutables.

## Requirements

### Requirement: Admin Orders Inbox and Order Detail Query
`GET /api/v1/admin/orders` y `GET /api/v1/admin/orders/{orderId}` (`ROLE_ADMIN`) MUST operar sobre la tienda autenticada. El listado paginado SHALL filtrar por `channel`, `status`, `q` (`orderNumber`, `customerName`, `customerInstagram`) y rango (`from`, `to`), exponiendo `isReservationOverdue`; el detalle SHALL devolver ítems, contacto/envío, `mpPaymentId` y notas.

#### Scenario: Filtrado de bandeja por canal, estado, busqueda libre y marca de reserva vencida
- **WHEN** un administrador consulta `GET /api/v1/admin/orders?channel=ONLINE_IG_LIVE&status=RESERVED_IG_LIVE&q=@camila`
- **THEN** el sistema responde `HTTP 200 OK` con la página de órdenes coincidentes de su tienda e informa `isReservationOverdue = true` para las reservas cuyo `reservationExpiresAt` ya venció

#### Scenario: Consulta de detalle de orden existente y rechazo de orden de otra tienda
- **WHEN** un administrador consulta `GET /api/v1/admin/orders/{orderId}` para una orden de su tienda
- **THEN** el sistema responde `HTTP 200 OK` con el detalle completo e ítems; si el `orderId` pertenece a otra tienda o no existe, responde `HTTP 404 Not Found`

### Requirement: Operational Order Status Transitions and Manual Stock Conflict Resolution
El endpoint `PATCH /api/v1/admin/orders/{orderId}/status` (`ROLE_ADMIN`) MUST validar únicamente las transiciones: `PAID_PENDING_DISPATCH -> READY_FOR_PICKUP | SHIPPED | COMPLETED`, `READY_FOR_PICKUP -> COMPLETED`, `SHIPPED -> COMPLETED` y `PAID_STOCK_CONFLICT -> CANCELLED | COMPLETED`. Las transiciones desde `PAID_STOCK_CONFLICT` MUST registrar la nota operativa sin modificar stock ni acreditar automáticamente el ledger. Cualquier transición inválida SHALL devolver `HTTP 409 Conflict`.

#### Scenario: Transicion operativa valida de despacho a retiro y completado
- **WHEN** un administrador actualiza una orden en `PAID_PENDING_DISPATCH` a `READY_FOR_PICKUP` y luego a `COMPLETED` vía `PATCH /api/v1/admin/orders/{orderId}/status`
- **THEN** ambas actualizaciones responden `HTTP 200 OK` persistiendo el nuevo estado y la nota operativa opcional

#### Scenario: Resolucion manual de PAID_STOCK_CONFLICT sin alterar stock ni ledger
- **WHEN** un administrador transiciona una orden en `PAID_STOCK_CONFLICT` a `COMPLETED` o `CANCELLED` vía `PATCH /api/v1/admin/orders/{orderId}/status`
- **THEN** la orden cambia al estado destino registrando la nota operativa, sin modificar `stock_available`/`stock_reserved` ni insertar filas en `merchant_ledger_entries`

#### Scenario: Rechazo de transicion de estado invalida
- **WHEN** un administrador intenta pasar una orden `CANCELLED` o `COMPLETED` a `SHIPPED` vía `PATCH /api/v1/admin/orders/{orderId}/status`
- **THEN** el sistema responde `HTTP 409 Conflict` (`ProblemDetail` en español) sin modificar la orden

### Requirement: Order Cancellation and Immutable Ledger Reversal
`POST /api/v1/admin/orders/{orderId}/cancel` (`ROLE_ADMIN`) MUST bloquear orden y productos (`SELECT ... FOR UPDATE`) y admitir solo: `RESERVED_IG_LIVE` (devuelve `stock_reserved` sin ledger), `IN_STORE/COMPLETED` y `ONLINE_IG_LIVE/PAID_PENDING_DISPATCH` (devuelven `stock_available` y registran contra-asientos negativos `SALE_REVERSAL`). Otros estados SHALL devolver `HTTP 409 Conflict`.

#### Scenario: Cancelacion de reserva IG Live devuelve stock reservado sin asientos contables
- **WHEN** un administrador cancela una orden en `RESERVED_IG_LIVE` vía `POST /api/v1/admin/orders/{orderId}/cancel`
- **THEN** la orden pasa a `CANCELLED`, `stock_reserved` vuelve a `stock_available` y no se insertan filas en `merchant_ledger_entries`

#### Scenario: Anulacion de venta presencial COMPLETED revierte stock y registra SALE_REVERSAL negativo
- **WHEN** un administrador cancela una orden `IN_STORE` en estado `COMPLETED` con `reason = "Error de cobro en caja"`
- **THEN** la orden pasa a `CANCELLED`, `stock_available` se incrementa en la cantidad vendida y se inserta un contra-asiento `SALE_REVERSAL` con monto negativo igual al `SALE_CREDIT` previo (sin borrar el asiento original) y `created_by_user_id` del administrador

#### Scenario: Cancelacion de orden ONLINE_IG_LIVE en PAID_PENDING_DISPATCH revierte stock y ledger
- **WHEN** un administrador cancela una orden `ONLINE_IG_LIVE` ya cobrada en `PAID_PENDING_DISPATCH`
- **THEN** la orden pasa a `CANCELLED`, `stock_available` se restituye y se registra el contra-asiento negativo `SALE_REVERSAL` correspondiente

#### Scenario: Rechazo de doble cancelacion o cancelacion de estado no permitido
- **WHEN** un administrador intenta cancelar una orden ya `CANCELLED` o una orden `WEB` en `COMPLETED` mediante `POST /api/v1/admin/orders/{orderId}/cancel`
- **THEN** el sistema responde `HTTP 409 Conflict` (`ProblemDetail` en español) sin alterar stock ni insertar contra-asientos duplicados
