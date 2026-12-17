# Design

## Context

Las Miliuna ya cuenta con un checkout web en 3 fases (`PublicCheckoutService` + `CheckoutTxService`), reserva temporal de stock con bloqueo pesimista (`SELECT ... FOR UPDATE ORDER BY id ASC`), cliente REST liviano hacia Mercado Pago (`MercadoPagoRestClientAdapter`), receptor de webhooks con validación HMAC (`MercadoPagoWebhookService` + `WebhookOrderTxService`) y job de expiración TTL (`OrderReservationExpirationScheduler`). Ver `proposal.md` para la motivación y las brechas detectadas para Sandbox y Producción sobre Render Free Tier (512 MB), Supabase PostgreSQL y Cloudflare Pages.

## Goals / Non-Goals

**Goals:**
- Endurecer la integración real de Checkout Pro (Sandbox y Live) manteniendo `RestClient` nativo sin sumar dependencias pesadas al fat JAR.
- Preservar la reserva de stock ante tarjetas rechazadas para permitir reintentos dentro del TTL de 15 minutos, registrando trazabilidad completa en `order_payment_events` y `orders`.
- Blindar el flujo contra cold starts o demoras de webhook en Render Free Tier mediante reconciliación activa (`sync-payment`) pública (con *short-circuit* y cooldown) y admin.
- Evitar pérdida de carrito y colisiones con la propia reserva en piezas únicas (`stockAvailable === 1`) difiriendo `clearCart()` y persistiendo la orden pendiente activa en `localStorage`.
- Mantener `OrderPricingService` como única fuente de cálculo de precios e ítems para acoplar un futuro spec de descuentos sin tocar pagos ni webhooks.
- Garantizar arranque *fail-fast* con credenciales inválidas en `live`/`sandbox` sin afectar jamás el perfil `demo` ni la suite de tests.

**Non-Goals:**
- Implementar descuentos, cupones o promociones (solo dejar el punto único de cálculo limpio y desacoplado).
- Implementar reembolsos automáticos vía API de Mercado Pago (`POST /v1/payments/{id}/refunds`) o Checkout Bricks/API embebido.
- Agregar medios de pago manuales sin Mercado Pago en la tienda web (WhatsApp sigue siendo estrictamente coordinación post-compra).

## Decisions

### 1. Mantener `RestClient` nativo en lugar del SDK oficial de Mercado Pago
- **Decisión:** Continuar usando `org.springframework.web.client.RestClient` en `MercadoPagoRestClientAdapter` (sin agregar `com.mercadopago:sdk-java`).
- **Motivo:** Render Free Tier limita la instancia a 512 MB de RAM (`-XX:MaxRAMPercentage=75.0`). Solo consumimos 3 endpoints de MP (`POST /checkout/preferences`, `GET /v1/payments/{id}`, `GET /v1/payments/search?external_reference=...`). `RestClient` evita decenas de MB de dependencias transitivas, mantiene tiempos de cold start bajos y permite testing determinístico con `MockRestServiceServer`.
- **Alternativa descartada:** SDK oficial de Mercado Pago (mayor footprint de memoria/JAR y menor control sobre serialización y timeouts).

### 2. Modos de operación (`live`, `sandbox`, `demo`) y validación *fail-fast* al arranque
- **Decisión:** Agregar `mode` (`live` por defecto; acepta `sandbox`, `demo`) y `startupValidationEnabled` (`true` por defecto, `false` en `AbstractIntegrationTest` y tests unitarios) a `MercadoPagoProperties`.
  - En `MercadoPagoRestClientAdapter.createPreference`: si `mode=sandbox`, prioriza `sandbox_init_point` (fallback `init_point`); si `mode=live`, prioriza `init_point` (fallback `sandbox_init_point`).
  - Nuevo `MercadoPagoStartupValidator` (`SmartInitializingSingleton` / `ApplicationRunner`):
    - Si `!startupValidationEnabled` o `mode=demo` -> no-op.
    - Si `mode=live`: exige `accessToken` no vacío, distinto del placeholder y que NO empiece con `TEST-`; exige `webhookSecret` no vacío y distinto del valor default local cuando `webhookSignatureVerificationEnabled=true`.
    - Si `mode=sandbox`: exige `accessToken` no vacío y distinto del placeholder `TEST-00000000-0000-0000-0000-000000000000`.
- **Motivo:** Evita deploys silenciosamente rotos en Render por credenciales faltantes o mezcladas entre Sandbox y Live, sin romper el perfil `demo` ni los tests en Testcontainers.

### 3. Preferencia de Checkout Pro compatible con TTL de 15 min y pruebas locales
- **Decisión:** En `MercadoPagoRestClientAdapter.createPreference`:
  - Enviar `payer: { name, email }` (cuando estén presentes) y `statement_descriptor: "LAS MILIUNA"`.
  - Enviar `payment_methods: { excluded_payment_types: [{ id: "ticket" }, { id: "atm" }] }` para bloquear Rapipago/Pago Fácil/cajeros cuya acreditación tarda días y colisionaría con la reserva de 15 min.
  - Enviar `auto_return: "approved"` únicamente cuando `frontendBaseUrl` no apunte a `localhost` ni `127.0.0.1` (Mercado Pago responde `400 Bad Request` si `auto_return` usa URLs locales HTTP).
  - Persistir tanto `mp_preference_id` como `mp_checkout_url` en `CheckoutTxService.attachPreferenceData(...)` para poder ofrecer "Retomar pago" desde el frontend.

### 4. Migración Flyway `V8` y auditoría append-only de pagos
- **Decisión:** Crear `V8__add_mp_payment_audit_and_checkout_url.sql`:
  - `ALTER TABLE orders` agrega:
    - `mp_checkout_url TEXT`
    - `mp_payment_status VARCHAR(40)`
    - `mp_payment_status_detail VARCHAR(80)`
    - `mp_payment_method_id VARCHAR(50)`
    - `mp_payment_type_id VARCHAR(40)`
  - `CREATE TABLE order_payment_events`:
    - `id UUID PRIMARY KEY`
    - `store_id UUID NOT NULL REFERENCES stores(id) ON DELETE CASCADE`
    - `order_id UUID NOT NULL REFERENCES orders(id) ON DELETE CASCADE`
    - `mp_payment_id VARCHAR(100)`
    - `event_source VARCHAR(30) NOT NULL` (`WEBHOOK`, `ACTIVE_SYNC`, `DEMO`)
    - `mp_status VARCHAR(40) NOT NULL`
    - `mp_status_detail VARCHAR(80)`
    - `mp_payment_method_id VARCHAR(50)`
    - `mp_payment_type_id VARCHAR(40)`
    - `transaction_amount NUMERIC(12, 2)`
    - `x_request_id VARCHAR(100)`
    - `created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()`
  - Índices: `idx_order_payment_events_order_created (order_id, created_at DESC)` y `idx_order_payment_events_mp_payment (mp_payment_id) WHERE mp_payment_id IS NOT NULL`.
- **Motivo:** Permite conservar el historial completo de intentos (ej. primer intento rechazado + segundo intento aprobado) sin perder datos en `orders` y facilita depuración en Sandbox/Producción.

### 5. Manejo de `rejected` vs `cancelled` en `WebhookOrderTxService`
- **Decisión:**
  - `approved`: mantiene el flujo existente (descuenta `stock_reserved` si `PENDING_PAYMENT`, o auto-recuperación/`PAID_STOCK_CONFLICT` si `EXPIRED`/`CANCELLED`), actualiza metadatos MP en `orders`, registra evento en `order_payment_events` y acredita `SALE_CREDIT` idempotentemente.
  - `rejected`, `in_process`, `pending`: registra evento en `order_payment_events` y actualiza `mp_payment_status`, `mp_payment_status_detail`, `mp_payment_method_id`, `mp_payment_type_id` en `orders`, pero **NO cambia el estado `PENDING_PAYMENT` ni libera `stock_reserved`** (el cliente puede reintentar otra tarjeta en Checkout Pro; si abandona, el scheduler de TTL libera el stock a los 15 min + gracia).
  - `cancelled`: registra evento, devuelve `stock_reserved -> stock_available`, actualiza metadatos y pasa la orden a `CANCELLED`.
  - En `MercadoPagoSignatureValidator`, normalizar `dataId.trim().toLowerCase(Locale.ROOT)` antes de construir el manifest HMAC.
- **Alternativa descartada:** Cancelar inmediatamente ante `rejected` (rompe el reintento de tarjeta nativo de Checkout Pro y provoca `PAID_STOCK_CONFLICT` evitables).

### 6. Reconciliación activa (`sync-payment`) con guardias anti-abuso y anti-cold-start
- **Decisión:** Crear `MercadoPagoSyncService` con dos puntos de entrada:
  1. Público: `POST /api/v1/public/orders/{orderNumber}/sync-payment?token={token}&paymentId={optional}`:
     - Valida `orderNumber` + `token` en tiempo constante (igual que `PublicOrderQueryService`).
     - **Short-circuit:** Si `order.status` ya es pagado (`PAID_PENDING_DISPATCH`, `PAID`, `PAID_STOCK_CONFLICT`, `READY_FOR_PICKUP`, `SHIPPED`, `COMPLETED`) o `CANCELLED`, retorna inmediatamente `PublicOrderStatusResponse` sin llamar a MP.
     - **Cooldown por orden:** `ConcurrentHashMap<UUID, Instant>` en memoria con ventana configurable (`app.mercadopago.sync-cooldown-seconds: 8`) y limpieza simple por tamaño/expiración. Si la orden fue consultada hace menos de 8s, retorna `PublicOrderStatusResponse` actual sin llamar a MP.
     - Si corresponde consultar MP (fuera de transacción DB): usa `getPaymentInfo(paymentId)` si vino `paymentId` válido y verifica que su `external_reference == order.id`; si no vino `paymentId`, usa `findLatestPaymentByExternalReference(order.id)` (`GET /v1/payments/search?external_reference={orderId}&sort=date_created&criteria=desc&limit=5`), priorizando un pago `approved` si existe entre los resultados.
     - Si encuentra un pago válido (moneda `ARS` y monto igual a `order.totalAmount`), delega a `WebhookOrderTxService.processVerifiedPayment(order.id, paymentInfo, PaymentEventSource.ACTIVE_SYNC, null)` y dispara `OrderNotificationPort` post-commit si transicionó a pagada.
  2. Admin: `POST /api/v1/admin/orders/{orderId}/sync-payment`:
     - Requiere `ROLE_ADMIN`, valida pertenencia al `storeId` y `paymentMethod == MERCADOPAGO`.
     - Permite reconciliar órdenes en `PENDING_PAYMENT` o `EXPIRED` (sin cooldown, con short-circuit si ya está pagada) y devuelve `AdminOrderDetailResponse`.

### 7. Desacoplamiento para futuros descuentos en `OrderPricingService`
- **Decisión:** Ampliar `OrderPricingService.PricedOrderItems` (o `OrderPricingResult`) para incluir `subtotalAmount`, `discountAmount`, `totalAmount` y `preferenceItems`, de modo que `CheckoutTxService` no hardcodee `totalAmount = subtotalAmount` ni `discountAmount = 0` por fuera. Hoy `discountAmount` es `0.00` y `totalAmount = subtotalAmount`, pero cuando se agreguen descuentos solo se modificará `OrderPricingService`.

### 8. Flujo de carrito, orden pendiente activa y UI en `/frontend`
- **Decisión:**
  - En `CartContext.jsx`: agregar estado persistido `pendingOrder` en `localStorage` (`miliuna_pending_order_v1`) con `{ orderNumber, publicAccessToken, checkoutUrl, reservationExpiresAt }`, con helper que lo descarta automáticamente si `reservationExpiresAt` ya venció.
  - En `CheckoutModal.jsx`: al recibir `201 Created`, llamar `setPendingOrder(...)` y redirigir a `response.checkoutUrl` **sin llamar `clearCart()`**.
  - En `CartDrawer.jsx` y `CheckoutModal.jsx`: si existe un `pendingOrder` vigente, mostrar un banner claro con acción directa **"Retomar pago en Mercado Pago"** (y enlace secundario a "Ver estado del pedido" + opción "Descartar aviso" si quiere armar otro pedido). Esto evita que al volver atrás con una pieza única (`stockAvailable === 1`) el usuario intente crear una segunda orden y reciba `409 Conflict` contra su propia reserva.
  - En `CheckoutReturn.jsx`:
    - Al montar, consultar `GET /api/v1/public/orders/{orderNumber}?token={token}`.
    - Si no es demo y `status === "PENDING_PAYMENT"`, invocar `syncPublicOrderPayment(orderNumber, token, mpPaymentIdFromQuery)` (tomando `payment_id` o `collection_id` si MP los agregó a la URL) y mantener el polling acotado.
    - Cuando el estado devuelto por el backend es pagado (`PAID_PENDING_DISPATCH`, `PAID`, `PAID_STOCK_CONFLICT`, `READY_FOR_PICKUP`, `SHIPPED`, `COMPLETED`), ejecutar `clearCart()` y `clearPendingOrder()`.
    - Si `status === "CANCELLED"` o `"EXPIRED"`, ejecutar `clearPendingOrder()` (conservando el carrito para reintentar).
    - Jerarquía de WhatsApp: botón principal verde prominente cuando el pago está confirmado; en `PENDING_PAYMENT`, botón principal **"Continuar pago en Mercado Pago"** (si `checkoutUrl` existe y no venció) + "Actualizar estado", y WhatsApp como enlace discreto secundario.
  - En `OrderDetailDrawer.jsx`: mostrar en "Pago y Entrega" los campos de MP (`mpPaymentId`, `mpPreferenceId`, `mpPaymentStatus`, `mpPaymentStatusDetail`, `mpPaymentMethodId` / `mpPaymentTypeId`) y en "Acciones operativas" el botón **"Verificar pago en Mercado Pago"** para órdenes `WEB` en `PENDING_PAYMENT` o `EXPIRED`.

## Risks / Trade-offs

- **[Stock retenido hasta 15 min si un usuario abandona tras tarjeta rechazada]** -> Mitigado porque el TTL de 15 min + gracia de 120s del scheduler libera el stock automáticamente, y el usuario que realmente quiere comprar puede reintentar otra tarjeta en Checkout Pro sin perder su pieza única.
- **[Cooldown en memoria (`ConcurrentHashMap`) no compartido entre múltiples instancias]** -> En Render Free Tier corre una única instancia; si a futuro escala horizontalmente, el riesgo es solo alguna llamada extra a MP, sin afectar consistencia (protegida por `FOR UPDATE` y constraints en PostgreSQL).
- **[Mercado Pago Sandbox vs Live credentials mix-up]** -> Mitigado con `MercadoPagoStartupValidator` fail-fast (aislado de `demo` y tests) y documentación exacta de variables de entorno por ambiente.

## Migration Plan

1. Aplicar migración Flyway `V8__add_mp_payment_audit_and_checkout_url.sql` (solo columnas nullable nuevas en `orders` y tabla nueva `order_payment_events`: 100% backward-compatible, sin downtime ni lock prolongado).
2. Desplegar en Staging (Render) con `MP_MODE=sandbox`, `MP_ACCESS_TOKEN=TEST-...` (vendedor de prueba), `MP_WEBHOOK_SECRET`, `APP_CHECKOUT_FRONTEND_BASE_URL` y `APP_CHECKOUT_WEBHOOK_BASE_URL`.
3. Ejecutar pruebas end-to-end en Sandbox con comprador de prueba (pago aprobado, pago rechazado + reintento aprobado, retorno con cold start / sync activo, expiración TTL).
4. Promover a Producción cambiando únicamente `MP_MODE=live`, `MP_ACCESS_TOKEN=APP_USR-...` y `MP_WEBHOOK_SECRET` productivo en Render.
