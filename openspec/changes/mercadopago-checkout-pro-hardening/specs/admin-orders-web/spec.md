# Spec Delta

## MODIFIED Requirements

### Requirement: Order Detail Drawer with Customer and Fulfillment Context
Al seleccionar una orden, la pantalla MUST consultar `GET /api/v1/admin/orders/{orderId}` y abrir un drawer de detalle con número de orden, canal, estado, fechas, datos del cliente, enlace directo a WhatsApp (`wa.me`) si hay teléfono, tipo de entrega (`STORE_PICKUP` / `SHIPPING`), dirección de envío, método de pago, notas, ítems y totales en ARS. Para órdenes con `paymentMethod === "MERCADOPAGO"` MUST mostrar además los metadatos de auditoría de Mercado Pago disponibles (`mpPaymentId`, `mpPreferenceId`, `mpPaymentStatus`, `mpPaymentStatusDetail`, medio/tipo de pago).

#### Scenario: Apertura de detalle de orden con envio y telefono del cliente
- **WHEN** el administrador hace clic en una orden `WEB` con `fulfillmentType === "SHIPPING"` y `customerPhone` cargado
- **THEN** el detalle despliega la dirección completa de envío, la lista de ítems con cantidades y precios unitarios, y un botón para abrir conversación de WhatsApp con el cliente

#### Scenario: Apertura de detalle de orden web pagada con MercadoPago muestra datos del pago
- **WHEN** el administrador abre el detalle de una orden `WEB` con `paymentMethod === "MERCADOPAGO"`, `mpPaymentId = "123456"`, `mpPreferenceId = "pref-1"`, `mpPaymentStatus = "approved"` y `mpPaymentMethodId = "visa"`
- **THEN** la sección "Pago y Entrega" del drawer muestra el ID de pago MP, el ID de preferencia, el estado/detalle de MP y el medio de pago utilizado

### Requirement: State-Driven Order Operations with Confirmation Guard
El detalle de orden MUST habilitar solo las acciones válidas para su estado y canal (`confirm-payment` en `RESERVED_IG_LIVE` deshabilitando `immediatePickup` si `fulfillmentType === "SHIPPING"`, `PATCH /status` para despacho y resolución de `PAID_STOCK_CONFLICT`, `POST /cancel` en reservas IG Live, `ONLINE_IG_LIVE + PAID_PENDING_DISPATCH` o `IN_STORE + COMPLETED`, y `POST /sync-payment` para órdenes `WEB` / `MERCADOPAGO` en `PENDING_PAYMENT` o `EXPIRED`), protegiendo acciones críticas con `<ConfirmDialog />` y refrescando detalle y tabla.

#### Scenario: Confirmacion de pago de reserva IG Live con envio deshabilita retiro inmediato
- **WHEN** el administrador abre una orden `RESERVED_IG_LIVE`, selecciona `fulfillmentType = "SHIPPING"` en el formulario de cobro y elige `TRANSFER_QR`
- **THEN** la casilla `immediatePickup` queda destildada y deshabilitada automáticamente, y al confirmar se envía `{ paymentMethod: "TRANSFER_QR", fulfillmentType: "SHIPPING", immediatePickup: false }` pasando la orden a `PAID_PENDING_DISPATCH`

#### Scenario: Cancelacion de venta presencial confirmada mediante ConfirmDialog
- **WHEN** el administrador solicita anular una orden `IN_STORE` en estado `COMPLETED` e ingresa un motivo
- **THEN** se muestra `<ConfirmDialog />` advirtiendo que la anulación devuelve el stock y genera contra-asiento `SALE_REVERSAL`; al confirmar se invoca `POST /api/v1/admin/orders/{id}/cancel` y la orden pasa a `CANCELLED`

#### Scenario: Administrador verifica pago de una orden web pendiente desde el drawer
- **WHEN** el administrador abre una orden `WEB` en estado `PENDING_PAYMENT` o `EXPIRED` y hace clic en **"Verificar pago en Mercado Pago"**
- **THEN** el frontend invoca `POST /api/v1/admin/orders/{orderId}/sync-payment`, actualiza el detalle de la orden y refresca la tabla de órdenes
