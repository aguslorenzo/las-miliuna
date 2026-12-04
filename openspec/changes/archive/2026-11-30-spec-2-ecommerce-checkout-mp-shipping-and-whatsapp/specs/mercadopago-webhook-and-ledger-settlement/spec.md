# mercadopago-webhook-and-ledger-settlement Specification

## Purpose

Define el receptor público de webhooks de MercadoPago con validación criptográfica HMAC-SHA256 fail-closed, verificación server-to-server de estado, monto y moneda antes de abrir transacción, procesamiento idempotente con bloqueo pesimista, resolución de pagos tardíos y acreditación automática del neto de cada emprendedor en `merchant_ledger_entries`.

## ADDED Requirements

### Requirement: Dual Webhook Validation (Fail-Closed HMAC Signature and Server-to-Server Verification)
El endpoint `POST /api/v1/public/webhooks/mercadopago` MUST responder `HTTP 200 OK` (no-op) ante eventos con `type`/`topic` distinto de `"payment"`, y para eventos `"payment"` MUST validar la firma HMAC-SHA256 de `x-signature` en tiempo constante (`HTTP 401 Unauthorized` si falla) y consultar `GET /v1/payments/{id}` fuera de transacción verificando `external_reference`, `currency_id == "ARS"` y `transaction_amount == order.total_amount`.

#### Scenario: Ignorado con HTTP 200 OK de eventos de webhook que no son de tipo payment
- **WHEN** MercadoPago envía una notificación con `type = "merchant_order"` o un ping sin tipo `"payment"` a `POST /api/v1/public/webhooks/mercadopago`
- **THEN** el sistema responde inmediatamente `HTTP 200 OK` como no-op sin consultar `GET /v1/payments/{id}` ni alterar órdenes

#### Scenario: Rechazo con HTTP 401 Unauthorized ante firma x-signature ausente o invalida
- **WHEN** se recibe una petición en `POST /api/v1/public/webhooks/mercadopago` con la verificación de firma habilitada y el header `x-signature` falta o tiene un hash HMAC inválido
- **THEN** el sistema rechaza la petición con `HTTP 401 Unauthorized` (`ProblemDetail` en español) sin consultar la API de MercadoPago ni modificar la orden

#### Scenario: Rechazo de pago cuando el monto o la moneda de MercadoPago no coinciden con la orden
- **WHEN** MercadoPago reporta en `GET /v1/payments/{id}` un `transaction_amount` distinto a `order.total_amount` o `currency_id` distinto a `"ARS"`
- **THEN** el sistema rechaza la acreditación con `HTTP 409 Conflict` y no aprueba la orden ni acredita el ledger

### Requirement: Idempotent Payment Approval and Net Merchant Ledger Settlement
Cuando el pago verificado tiene estado `approved` y la orden bloqueada (`SELECT ... FOR UPDATE`) está en `PENDING_PAYMENT`, el sistema MUST descontar `stock_reserved`, guardar `mp_payment_id` y `paid_at`, cambiar el estado a `PAID_PENDING_DISPATCH` e insertar un único asiento `SALE_CREDIT` en `merchant_ledger_entries` por cada `merchant_id` de la orden con `amount = SUM(merchant_earning_amount)` (neto ya descontada la comisión de la tienda).

#### Scenario: Aprobacion de pago e impacto neto agrupado por emprendedor en merchant_ledger_entries
- **WHEN** llega un webhook `approved` válido para una orden `PENDING_PAYMENT` con ítems de un emprendedor cuyo subtotal es `$10.000,00` y comisión de tienda es `10%` (`merchant_earning_amount = $9.000,00`)
- **THEN** la orden pasa a `PAID_PENDING_DISPATCH`, `stock_reserved` baja en la cantidad comprada y se inserta un asiento `SALE_CREDIT` en `merchant_ledger_entries` con `amount = 9000.00` y `order_id` asociado

#### Scenario: Idempotencia estricta ante reintentos duplicados del mismo webhook de MercadoPago
- **WHEN** MercadoPago envía dos o más veces el webhook `approved` para la misma orden y el mismo `paymentId`
- **THEN** la primera ejecución procesa la transición y las siguientes responden `HTTP 200 OK` como no-op sin descontar stock dos veces ni duplicar asientos en `merchant_ledger_entries`

### Requirement: Late Payment Handling on Expired Orders (Auto-Recovery vs Stock Conflict)
Si llega un pago `approved` válido para una orden `EXPIRED`, el sistema MUST bloquear los productos de la orden (`SELECT ... FOR UPDATE` por `id ASC`): si todos tienen `stock_available >= quantity`, descuenta `stock_available`, pasa la orden a `PAID_PENDING_DISPATCH` y acredita `SALE_CREDIT` en el ledger; si falta stock, conserva el stock sin acreditar el ledger, pasa la orden a `PAID_STOCK_CONFLICT` y responde `HTTP 200 OK`.

#### Scenario: Auto-recuperacion de pago tardio cuando el stock sigue disponible (Caso 3A)
- **WHEN** una orden pasó a `EXPIRED` y liberó su unidad a `stock_available = 1`, y minutos después llega un webhook `approved` válido mientras `stock_available` sigue siendo `1`
- **THEN** el sistema descuenta `stock_available` a `0`, actualiza la orden a `PAID_PENDING_DISPATCH`, guarda `mp_payment_id` e inserta el asiento `SALE_CREDIT` correspondiente

#### Scenario: Registro de PAID_STOCK_CONFLICT en pago tardio cuando el stock fue vendido a otro cliente (Caso 3B)
- **WHEN** una orden pasó a `EXPIRED` y otra compra consumió la última unidad (`stock_available = 0`), y luego llega un webhook `approved` tardío para la primera orden
- **THEN** el sistema conserva `stock_available = 0`, actualiza la orden a `PAID_STOCK_CONFLICT` guardando `mp_payment_id` y una nota explicativa, no inserta asientos en `merchant_ledger_entries` y responde `HTTP 200 OK`

### Requirement: Rejected or Cancelled Payment Stock Release
Cuando el pago verificado en MercadoPago tiene estado `rejected` o `cancelled` y la orden está en `PENDING_PAYMENT`, el sistema MUST devolver `stock_reserved` a `stock_available`, guardar `mp_payment_id` y cambiar el estado de la orden a `CANCELLED`.

#### Scenario: Liberacion de stock reservado cuando el pago es rechazado o cancelado
- **WHEN** llega un webhook cuyo pago en MercadoPago tiene estado `rejected` para una orden en `PENDING_PAYMENT` con `stock_reserved = 1`
- **THEN** el sistema devuelve la unidad a `stock_available`, deja `stock_reserved = 0` y cambia la orden a `CANCELLED`
