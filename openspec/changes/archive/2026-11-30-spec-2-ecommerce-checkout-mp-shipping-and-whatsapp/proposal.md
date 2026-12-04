# Proposal: Spec 2 — Checkout E-Commerce, Reserva Temporal (TTL), Integración con MercadoPago, Estimador de Envío por CP y Disparo a WhatsApp

## Why

Con el catálogo público, la gestión de inventario multi-emprendedor y el bloqueo operativo (`@RequireOnlineStoreOpen`) ya implementados en los Specs 0 y 1, **Las Mili y Una** necesita cerrar el flujo completo de compra online: permitir que los clientes estimen el costo informativo de envío por código postal, inicien un checkout web con reserva atómica temporal (TTL) sobre piezas artesanales de stock único sin mantener bloqueos de base de datos durante llamadas HTTP externas a MercadoPago, procesen webhooks idempotentes con validación criptográfica y verificación server-to-server (incluyendo el manejo seguro de pagos tardíos e impacto automático del neto en `merchant_ledger_entries`), liberen automáticamente reservas vencidas mediante un job `@Scheduled` y accedan a su resumen post-pago con disparo directo al WhatsApp de Milagros para coordinar la entrega.

## What Changes

- **Migración Flyway V3 (`V3__add_checkout_shipping_patterns_and_mp_fields.sql`) y Evolución del Dominio JPA**:
  - En `shipping_zones`: adición de `zip_code_patterns TEXT NOT NULL` (lista separada por comas de CPs exactos, rangos `5000-5099`, prefijos `50*` o comodín `*`) y `priority INTEGER NOT NULL DEFAULT 0`.
  - En `stores`: adición de `whatsapp_phone VARCHAR(50)` y actualización de `DataSeeder` para inicializarlo desde `app.seeder.store-whatsapp-phone`.
  - En `orders`: adición de `mp_preference_id VARCHAR(100)`, `mp_payment_id VARCHAR(100)` con restricción `UNIQUE (store_id, mp_payment_id)`, `public_access_token VARCHAR(64) NOT NULL` y `paid_at TIMESTAMPTZ`.
  - En `OrderStatus` (enum Java): incorporación de los estados `PAID_PENDING_DISPATCH` y `PAID_STOCK_CONFLICT`.
  - En `merchant_ledger_entries`: creación del índice único parcial `uq_ledger_order_merchant_sale ON merchant_ledger_entries (order_id, merchant_id, entry_type) WHERE order_id IS NOT NULL AND entry_type = 'SALE_CREDIT'` para garantizar idempotencia contable a nivel motor PostgreSQL.
  - Exposición de consultas con bloqueo pesimista (`@Lock(LockModeType.PESSIMISTIC_WRITE)`) en `ProductRepository` (ordenadas por `id ASC`) y `OrderRepository`, más consulta nativa `FOR UPDATE SKIP LOCKED` para el job de expiración.
- **Estimador de Envío por Código Postal (Informativo)**:
  - **Admin (`/api/v1/admin/shipping-zones`, `ROLE_ADMIN`)**: CRUD completo para crear, listar, actualizar y desactivar zonas de envío (`name`, `zipCodePatterns`, `price`, `priority`, `isActive`).
  - **Público (`GET /api/v1/public/shipping/estimate?zipCode=...`)**: evaluación determinística de zonas activas por prioridad y especificidad de patrón (`EXACT` > `RANGE` > `PREFIX` > `WILDCARD`), devolviendo `{ matched: true, zoneId, zoneName, estimatedPrice, label }` o el fallback `{ matched: false, zoneId: null, zoneName: null, estimatedPrice: null, label: "Envío a coordinar con la tienda" }`.
  - **Regla Contable Estricta**: el costo de envío es 100% informativo y se coordina/abona aparte con Milagros por WhatsApp; en el checkout `order.total_amount` es estrictamente igual a `order.subtotal_amount` (`shipping_amount` se registra solo como referencia informativa).
- **Checkout Web en 3 Fases sin Locks durante HTTP y Preferencia MercadoPago (`POST /api/v1/public/checkout`)**:
  - Protegido con `@RequireOnlineStoreOpen` (`HTTP 423 Locked` cuando el local físico está en `POS_OPEN_WEB_PAUSED`).
  - Integración con MercadoPago Checkout Pro mediante `RestClient` nativo de Spring Boot 4 (`PaymentGatewayPort` -> `MercadoPagoRestClientAdapter`, `connectTimeout: 5s`, `readTimeout: 10s`), sin usar `mercadopago-sdk-java`.
  - Orquestación desacoplada en 3 fases para jamás retener locks de PostgreSQL durante I/O de red:
    1. **Tx 1 (Reserva atómica)**: valida productos activos y visibles en web (`BOTH`, `WEB_ONLY`), adquiere `SELECT ... FOR UPDATE` sobre `products` ordenados por `id ASC`, mueve `quantity` de `stock_available` a `stock_reserved`, calcula `subtotal_amount` (`== total_amount`), `commission_percentage_snapshot`, `store_commission_amount` y `merchant_earning_amount` (`HALF_UP`), genera `public_access_token` criptográfico (32+ chars) y persiste `Order` (`PENDING_PAYMENT`, `reservation_expires_at = now + TTL`) + `OrderItems`.
    2. **Fuera de Tx**: invoca `paymentGatewayPort.createPreference(...)` con `external_reference = order.id`, ventana de expiración sincronizada al TTL, `back_urls` con `orderNumber` y `token`, y `notification_url`.
    3. **Tx 2 (Confirmación o Compensación)**: si MercadoPago responde OK, persiste `mp_preference_id`; si falla o da timeout, ejecuta compensación inmediata en una transacción independiente liberando `stock_reserved -> stock_available` y marcando la orden como `CANCELLED`.
- **Webhook Idempotente de MercadoPago con Validación Dual y Manejo de Pagos Tardíos (`POST /api/v1/public/webhooks/mercadopago`)**:
  - Ignorado temprano (`HTTP 200 OK` no-op) cuando el evento recibido no corresponde a un pago (`type` / `topic` distinto de `"payment"`, como `merchant_order` o pings de prueba), sin invocar `GET /v1/payments/{id}`.
  - Resolución del tenant a partir de la orden referenciada en `external_reference` (`order.id`), sin depender de `X-Store-Slug`.
  - **Validación Dual**:
    1. Verificación criptográfica HMAC-SHA256 fail-closed del header `x-signature` (`id:{data.id};request-id:{x-request-id};ts:{ts};`) usando `MessageDigest.isEqual` (`HTTP 401 Unauthorized` si falta o es inválida, salvo desactivación explícita de desarrollo `app.mercadopago.webhook-signature-verification-enabled=false`).
    2. Consulta server-to-server `GET /v1/payments/{id}` fuera de transacción, validando coincidencia de `external_reference`, `currency_id == "ARS"` y `transaction_amount == order.totalAmount`.
  - **Transición Transaccional Idempotente** (`SELECT ... FOR UPDATE` sobre `Order` y `Products` ordenados por `id ASC`):
    - Si el pago es `approved` en `PENDING_PAYMENT`: descuenta `stock_reserved`, registra `mp_payment_id` y `paid_at`, pasa a `PAID_PENDING_DISPATCH`, inserta asientos `SALE_CREDIT` en `merchant_ledger_entries` agrupados por `merchant_id` por `SUM(merchant_earning_amount)` (neto de comisión) y devuelve un DTO inmutable (`OrderPaidNotificationPayload`) para que `MercadoPagoWebhookService` invoque `orderNotificationPort.notifyOrderPaid(payload)` **fuera de la transacción** (post-commit, compatible con `open-in-view: false`).
    - Si el pago es `approved` sobre una orden ya `EXPIRED` (**Pago Tardío**): si hay `stock_available >= quantity` en todos los ítems (Caso 3A), auto-recupera descontando `stock_available`, pasa a `PAID_PENDING_DISPATCH`, acredita el ledger y retorna el DTO inmutable para notificar post-commit; si falta stock en algún ítem (Caso 3B), no modifica stock ni acredita ledger, marca la orden en `PAID_STOCK_CONFLICT` con nota de auditoría y responde `200 OK`.
    - Si el pago es `rejected` o `cancelled` en `PENDING_PAYMENT`: libera `stock_reserved -> stock_available` y marca `CANCELLED`.
- **Job de Expiración de Reservas (TTL), Consulta Pública Segura y Disparo a WhatsApp**:
  - Job `@Scheduled` que consulta órdenes `PENDING_PAYMENT` vencidas (`reservation_expires_at < now - gracePeriod`) aprovechando `idx_orders_pending_expiration` con `FOR UPDATE SKIP LOCKED`, expirando cada orden en su propia transacción aislada (`REQUIRES_NEW`) para devolver `stock_reserved -> stock_available` y marcarla `EXPIRED`.
  - Endpoint público `GET /api/v1/public/orders/{orderNumber}?token={publicAccessToken}` protegido con comparación en tiempo constante (`MessageDigest.isEqual`, respondiendo `404 Not Found` si no coincide) que devuelve el resumen de compra, `mpPaymentId`, datos mínimos no sensibles de entrega y `whatsappUrl` (`https://wa.me/...`) pre-armado para Milagros.
  - Puerto `OrderNotificationPort` con adaptador por defecto `LoggingOrderNotificationAdapter`.

## Capabilities

### New Capabilities
- `shipping-zone-management-and-estimation`: CRUD administrativo (`ROLE_ADMIN`) de zonas de envío por patrones de código postal (`exact`, `range`, `prefix`, `wildcard`) con prioridad y estimador público informativo `GET /api/v1/public/shipping/estimate` con fallback `"Envío a coordinar con la tienda"`.
- `ecommerce-checkout-and-ttl-reservation`: Flujo de checkout web (`POST /api/v1/public/checkout`) protegido por `@RequireOnlineStoreOpen`, orquestado en 3 fases sin locks de DB durante llamadas HTTP a MercadoPago (`RestClient`), con bloqueo pesimista determinístico (`id ASC`), regla contable `total_amount == subtotal_amount`, compensación automática ante fallo del gateway y job `@Scheduled` de expiración TTL con `FOR UPDATE SKIP LOCKED` y transacciones `REQUIRES_NEW` por orden.
- `mercadopago-webhook-and-ledger-settlement`: Receptor de webhooks de MercadoPago (`POST /api/v1/public/webhooks/mercadopago`) con validación dual (HMAC-SHA256 `x-signature` fail-closed + verificación server-to-server `GET /v1/payments/{id}` de monto y moneda ARS), procesamiento transaccional idempotente, resolución de pagos tardíos (auto-recuperación `PAID_PENDING_DISPATCH` vs `PAID_STOCK_CONFLICT`) e impacto contable neto (`SUM(merchant_earning_amount)`) en `merchant_ledger_entries`.
- `public-order-status-and-whatsapp-dispatch`: Consulta pública segura de estado de orden (`GET /api/v1/public/orders/{orderNumber}?token=...`) protegida por `publicAccessToken` en tiempo constante, generación dinámica del enlace `whatsappUrl` (`wa.me`) con resumen completo de compra y puerto `OrderNotificationPort` (`LoggingOrderNotificationAdapter`).

### Modified Capabilities
- `core-database-schema`: Incorporación de la migración `V3__add_checkout_shipping_patterns_and_mp_fields.sql` (`zip_code_patterns` y `priority` en `shipping_zones`, `whatsapp_phone` en `stores` + seed en `DataSeeder`, `mp_preference_id`, `mp_payment_id` único por tienda, `public_access_token` y `paid_at` en `orders`, índice único parcial `uq_ledger_order_merchant_sale` en `merchant_ledger_entries` y nuevos valores en `OrderStatus`).

## Impact

- **Base de Datos y Migraciones**:
  - Nueva migración `backend/src/main/resources/db/migration/V3__add_checkout_shipping_patterns_and_mp_fields.sql`.
- **Código Backend (`com.miliuna.api`)**:
  - `ApiApplication` / configuración: habilitación de `@EnableScheduling` condicional por propiedad y configuración de `RestClient` para MercadoPago (`app.mercadopago.*` y `app.checkout.*`).
  - `store`: actualización de `Store` (`whatsappPhone`), `ShippingZone` (`zipCodePatterns`, `priority`), `ShippingZoneRepository`, `DataSeeder` (`storeWhatsappPhone`) y nuevos controladores/servicios para `/api/v1/admin/shipping-zones`, `/api/v1/public/shipping/estimate` y el matcher `ZipCodePatternMatcher`.
  - `catalog`: extensión de `ProductRepository` con consulta `@Lock(LockModeType.PESSIMISTIC_WRITE)` por `storeId` e `id IN (...)` ordenada por `id ASC`.
  - `order`: actualización de `Order`, `OrderStatus` (`PAID_PENDING_DISPATCH`, `PAID_STOCK_CONFLICT`) y `OrderRepository`; nuevos paquetes `order/api`, `order/service`, `order/gateway` (`PaymentGatewayPort`, `MercadoPagoRestClientAdapter`, `MercadoPagoSignatureValidator`), `order/notification` (`OrderNotificationPort`, `LoggingOrderNotificationAdapter`, `WhatsappLinkBuilder`) y `order/job` (`OrderReservationExpirationScheduler`, `OrderExpirationTxService`).
  - `ledger`: extensión de `MerchantLedgerEntryRepository` para verificar existencia e insertar asientos `SALE_CREDIT` respaldados por `uq_ledger_order_merchant_sale`.
- **Testing**:
  - Tests unitarios para `ZipCodePatternMatcher`, `MercadoPagoSignatureValidator`, `WhatsappLinkBuilder` y `MercadoPagoRestClientAdapter` (`MockRestServiceServer`).
  - Tests de integración con Testcontainers (`postgres:16-alpine`) para migración `V3`, estimador de CP, checkout 3 fases, concurrencia real con `stock = 1`, compensación por falla de MercadoPago, webhook idempotente, pagos tardíos (Casos 3A y 3B), job de expiración TTL y seguridad del `publicAccessToken`.
