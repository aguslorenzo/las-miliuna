# admin-orders-web Specification

## Purpose

Define la bandeja operativa `/admin/ordenes` para consultar órdenes paginadas de todos los canales sincronizadas con parámetros URL, inspeccionar su detalle completo y ejecutar transiciones de despacho, cobro de reservas IG Live, resolución de conflictos de stock y anulaciones seguras.

## Requirements

### Requirement: URL-Synchronized Paginated Orders Inbox
La pantalla `/admin/ordenes` MUST listar órdenes desde `GET /api/v1/admin/orders` sincronizando filtros (`status`, `channel`, `q`, `from`, `to`, `page`) con `useSearchParams`. Las fechas locales AR (`YYYY-MM-DD`) MUST convertirse a `Instant` ISO-8601 (`-03:00`). La tabla MUST mostrar badges para los estados reales del backend y destacar visualmente reservas con `isReservationOverdue === true`.

#### Scenario: Ingreso a bandeja con filtro preaplicado desde la URL
- **WHEN** el administrador navega a `/admin/ordenes?status=PAID_PENDING_DISPATCH`
- **THEN** el selector de estado se inicializa en `PAID_PENDING_DISPATCH` y la grilla consulta `GET /api/v1/admin/orders?status=PAID_PENDING_DISPATCH` mostrando únicamente las órdenes pendientes de despacho

#### Scenario: Destacado visual de reservas IG Live vencidas
- **WHEN** el listado devuelve una orden con `status === "RESERVED_IG_LIVE"` e `isReservationOverdue === true`
- **THEN** la fila muestra un indicador visual destacado de reserva vencida junto a la fecha de vencimiento

### Requirement: Order Detail Drawer with Customer and Fulfillment Context
Al seleccionar una orden, la pantalla MUST consultar `GET /api/v1/admin/orders/{orderId}` y abrir un drawer o modal de detalle con número de orden, canal, estado, fechas, datos del cliente, enlace directo a WhatsApp (`wa.me`) si hay teléfono, tipo de entrega (`STORE_PICKUP` / `SHIPPING`), dirección de envío, método de pago, notas, ítems y totales en ARS.

#### Scenario: Apertura de detalle de orden con envio y telefono del cliente
- **WHEN** el administrador hace clic en una orden `WEB` con `fulfillmentType === "SHIPPING"` y `customerPhone` cargado
- **THEN** el detalle despliega la dirección completa de envío, la lista de ítems con cantidades y precios unitarios, y un botón para abrir conversación de WhatsApp con el cliente

### Requirement: State-Driven Order Operations with Confirmation Guard
El detalle de orden MUST habilitar solo las acciones válidas para su estado y canal (`confirm-payment` en `RESERVED_IG_LIVE` deshabilitando `immediatePickup` si `fulfillmentType === "SHIPPING"`, `PATCH /status` para despacho y resolución de `PAID_STOCK_CONFLICT`, y `POST /cancel` en reservas IG Live, `ONLINE_IG_LIVE + PAID_PENDING_DISPATCH` o `IN_STORE + COMPLETED`), protegiendo acciones críticas con `<ConfirmDialog />` y refrescando detalle y tabla.

#### Scenario: Confirmacion de pago de reserva IG Live con envio deshabilita retiro inmediato
- **WHEN** el administrador abre una orden `RESERVED_IG_LIVE`, selecciona `fulfillmentType = "SHIPPING"` en el formulario de cobro y elige `TRANSFER_QR`
- **THEN** la casilla `immediatePickup` queda destildada y deshabilitada automáticamente, y al confirmar se envía `{ paymentMethod: "TRANSFER_QR", fulfillmentType: "SHIPPING", immediatePickup: false }` pasando la orden a `PAID_PENDING_DISPATCH`

#### Scenario: Cancelacion de venta presencial confirmada mediante ConfirmDialog
- **WHEN** el administrador solicita anular una orden `IN_STORE` en estado `COMPLETED` e ingresa un motivo
- **THEN** se muestra `<ConfirmDialog />` advirtiendo que la anulación devuelve el stock y genera contra-asiento `SALE_REVERSAL`; al confirmar se invoca `POST /api/v1/admin/orders/{id}/cancel` y la orden pasa a `CANCELLED`
