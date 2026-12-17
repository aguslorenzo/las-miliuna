# Spec Delta

## MODIFIED Requirements

### Requirement: Dual Webhook Validation (Fail-Closed HMAC Signature and Server-to-Server Verification)
El endpoint `POST /api/v1/public/webhooks/mercadopago` MUST responder `HTTP 200 OK` (no-op) ante eventos con `type`/`topic` distinto de `"payment"`, y para eventos `"payment"` MUST validar la firma HMAC-SHA256 de `x-signature` en tiempo constante (`HTTP 401 Unauthorized` si falla) normalizando `data.id` a minúsculas según la especificación de MercadoPago, y consultar `GET /v1/payments/{id}` fuera de transacción verificando `external_reference`, `currency_id == "ARS"` y `transaction_amount == order.total_amount`.

#### Scenario: Validacion HMAC exitosa con data.id alfanumerico normalizado a minusculas
- **WHEN** MercadoPago envía un webhook con un `data.id` alfanumérico con mayúsculas y `x-signature` calculada sobre `data.id` en minúsculas
- **THEN** el validador normaliza `data.id` a minúsculas antes de calcular el HMAC y acepta la firma como válida

#### Scenario: Ignorado con HTTP 200 OK de eventos de webhook que no son de tipo payment
- **WHEN** MercadoPago envía una notificación con `type = "merchant_order"` o un ping sin tipo `"payment"` a `POST /api/v1/public/webhooks/mercadopago`
- **THEN** el sistema responde inmediatamente `HTTP 200 OK` como no-op sin consultar `GET /v1/payments/{id}` ni alterar órdenes

#### Scenario: Rechazo con HTTP 401 Unauthorized ante firma x-signature ausente o invalida
- **WHEN** se recibe una petición en `POST /api/v1/public/webhooks/mercadopago` con la verificación de firma habilitada y el header `x-signature` falta o tiene un hash HMAC inválido
- **THEN** el sistema rechaza la petición con `HTTP 401 Unauthorized` (`ProblemDetail` en español) sin consultar la API de MercadoPago ni modificar la orden

#### Scenario: Rechazo de pago cuando el monto o la moneda de MercadoPago no coinciden con la orden
- **WHEN** MercadoPago reporta en `GET /v1/payments/{id}` un `transaction_amount` distinto a `order.total_amount` o `currency_id` distinto a `"ARS"`
- **THEN** el sistema rechaza la acreditación con `HTTP 409 Conflict` y no aprueba la orden ni acredita el ledger

### Requirement: Rejected or Cancelled Payment Stock Release
Ante pagos verificados en estado `rejected`, `pending` o `in_process` sobre una orden `PENDING_PAYMENT`, el sistema MUST registrar el intento en `order_payment_events` y actualizar los metadatos MP en la orden, manteniendo `PENDING_PAYMENT` y `stock_reserved` intactos para permitir reintentos hasta el vencimiento del TTL. Ante un pago en estado `cancelled`, MUST devolver `stock_reserved` a `stock_available`, registrar el evento y pasar la orden a `CANCELLED`.

#### Scenario: Liberacion de stock reservado cuando el pago es rechazado o cancelado
- **WHEN** llega un webhook cuyo pago en MercadoPago tiene estado `cancelled` para una orden en `PENDING_PAYMENT` con `stock_reserved = 1`
- **THEN** el sistema devuelve la unidad a `stock_available`, deja `stock_reserved = 0`, registra el evento en `order_payment_events` y cambia la orden a `CANCELLED`

#### Scenario: Pago rechazado registra auditoria pero conserva reserva activa para reintento
- **WHEN** llega un webhook válido cuyo pago en MercadoPago tiene estado `rejected` (`status_detail = "cc_rejected_insufficient_amount"`) para una orden en `PENDING_PAYMENT` con `stock_reserved = 1`
- **THEN** el sistema inserta un registro en `order_payment_events`, actualiza `mp_payment_status = "rejected"` y `mp_payment_status_detail = "cc_rejected_insufficient_amount"` en la orden, mantiene el estado en `PENDING_PAYMENT` y conserva `stock_reserved = 1`

#### Scenario: Segundo intento aprobado tras rechazo previo liquida la orden normalmente
- **WHEN** tras un intento `rejected` sobre una orden aún en `PENDING_PAYMENT`, el comprador reintenta con otra tarjeta y llega un webhook `approved` con un nuevo `mp_payment_id`
- **THEN** el sistema registra el nuevo evento en `order_payment_events`, guarda el nuevo `mp_payment_id`, descuenta `stock_reserved`, cambia la orden a `PAID_PENDING_DISPATCH` y acredita `SALE_CREDIT` una única vez

## ADDED Requirements

### Requirement: Payment Audit Trail and Metadata Persistence
Todo evento de pago verificado (`WEBHOOK`, `ACTIVE_SYNC` o `DEMO`) MUST quedar registrado de forma append-only en `order_payment_events`, y la orden MUST persistir los metadatos de pago de MercadoPago (`mp_payment_status`, `mp_payment_status_detail`, `mp_payment_method_id`, `mp_payment_type_id`).

#### Scenario: Evento aprobado persiste metadatos en orden y registro en order_payment_events
- **WHEN** se procesa un pago aprobado con `payment_method_id = "visa"`, `payment_type_id = "credit_card"` y `status_detail = "accredited"`
- **THEN** la orden refleja esos metadatos y existe una fila inmutable en `order_payment_events` con `event_source` y el detalle del pago

### Requirement: Active Payment Reconciliation Endpoints with Guardrails
El sistema MUST exponer `POST /api/v1/public/orders/{orderNumber}/sync-payment?token={token}` y `POST /api/v1/admin/orders/{orderId}/sync-payment` para verificar el pago server-to-server contra MercadoPago y aplicar la transición idempotente. El endpoint público MUST hacer *short-circuit* sin llamar a MercadoPago en órdenes ya pagadas o `CANCELLED`, y MUST aplicar un cooldown mínimo por orden (8s).

#### Scenario: Reconciliacion publica confirma orden pagada aunque el webhook este demorado
- **WHEN** una orden está en `PENDING_PAYMENT` porque el webhook sufrió un cold start y el cliente invoca `POST /api/v1/public/orders/{orderNumber}/sync-payment?token={token}&paymentId=12345` mientras MercadoPago ya reporta el pago `approved`
- **THEN** el backend verifica el pago contra MercadoPago, transiciona la orden a `PAID_PENDING_DISPATCH`, acredita el ledger y devuelve `HTTP 200 OK` con el estado actualizado

#### Scenario: Short-circuit y cooldown en sync-payment publico evitan llamadas repetidas a MercadoPago
- **WHEN** una orden ya está en `PAID_PENDING_DISPATCH` (o ya fue sincronizada hace menos de 8 segundos) y se vuelve a invocar `POST /api/v1/public/orders/{orderNumber}/sync-payment?token={token}`
- **THEN** el sistema responde `HTTP 200 OK` con el estado actual de la orden sin realizar ninguna llamada HTTP saliente a MercadoPago

#### Scenario: Administrador fuerza verificacion de pago desde el panel admin
- **WHEN** un usuario `ADMIN` invoca `POST /api/v1/admin/orders/{orderId}/sync-payment` sobre una orden `WEB` en `PENDING_PAYMENT` o `EXPIRED`
- **THEN** el backend consulta MercadoPago por `external_reference`, aplica la transición idempotente correspondiente (`PAID_PENDING_DISPATCH` o `PAID_STOCK_CONFLICT`) y devuelve `AdminOrderDetailResponse` actualizado
