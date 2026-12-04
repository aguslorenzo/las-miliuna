# Technical Design: Spec 2 — Checkout E-Commerce, Reserva Temporal (TTL), Integración con MercadoPago, Estimador de Envío por CP y Disparo a WhatsApp

## Context

Los Specs 0 y 1 dejaron operativos el esquema multi-tenant (`V1`, `V2`), las entidades JPA (`Store`, `ShippingZone`, `Product`, `Order`, `OrderItem`, `MerchantLedgerEntry`), el guard `@RequireOnlineStoreOpen` (`HTTP 423 Locked`), `StoreContextResolver`, `GlobalExceptionHandler` (`ProblemDetail` RFC 7807 en español) y el catálogo público/admin en `/backend` (Java 21, Spring Boot 4.1.2, PostgreSQL 16).
Ver [proposal.md](proposal.md) para la motivación de negocio y el alcance funcional completo del Spec 2.

## Goals / Non-Goals

**Goals:**
- Evolucionar el esquema de PostgreSQL 16 mediante `V3__add_checkout_shipping_patterns_and_mp_fields.sql` manteniendo `ddl-auto=validate` y garantizando idempotencia a nivel motor (`UNIQUE(store_id, mp_payment_id)` y `uq_ledger_order_merchant_sale`).
- Implementar un evaluador determinístico de códigos postales (`ZipCodePatternMatcher`) para el estimador público de envío (`/api/v1/public/shipping/estimate`) y el CRUD administrativo (`/api/v1/admin/shipping-zones`).
- Orquestar `POST /api/v1/public/checkout` en 3 fases desacopladas (`CheckoutTxService` + `PaymentGatewayPort` + confirmación/compensación) para que ningún bloqueo pesimista (`SELECT ... FOR UPDATE`) de PostgreSQL permanezca abierto durante una llamada HTTP a MercadoPago.
- Integrar MercadoPago Checkout Pro usando `RestClient` nativo de Spring Boot 4 con `SimpleClientHttpRequestFactory` (`connectTimeout: 5s`, `readTimeout: 10s`), fácil de probar con `MockRestServiceServer`.
- Implementar `POST /api/v1/public/webhooks/mercadopago` con validación dual (HMAC-SHA256 `x-signature` fail-closed + consulta server-to-server `GET /v1/payments/{id}` fuera de transacción), resolución de pagos tardíos (`PAID_PENDING_DISPATCH` vs `PAID_STOCK_CONFLICT`) e impacto neto (`SUM(merchant_earning_amount)`) en `merchant_ledger_entries`.
- Implementar el job `@Scheduled` de expiración de reservas TTL con `FOR UPDATE SKIP LOCKED` y aislamiento transaccional `REQUIRES_NEW` por orden, además del endpoint público de estado protegido por `publicAccessToken` en tiempo constante con armado del enlace `wa.me`.

**Non-Goals:**
- Cobrar el envío dentro de MercadoPago (`order.total_amount` es siempre igual a `order.subtotal_amount`; el envío es 100% informativo y se coordina por WhatsApp).
- Ventas presenciales en mostrador (POS), reservas manuales de Instagram Live o tablero financiero de liquidaciones y alquileres (Specs 3 y 4).
- Integración paga con WhatsApp Business Cloud API de Meta (en este MVP se utiliza link `wa.me` pre-armado + `OrderNotificationPort` con `LoggingOrderNotificationAdapter`).

## Decisions

### 1. Evolución del Esquema en Flyway V3 (`V3__add_checkout_shipping_patterns_and_mp_fields.sql`)
- **Decisión**:
  ```sql
  -- 1. Shipping Zones: zip code patterns & priority
  ALTER TABLE shipping_zones
      ADD COLUMN zip_code_patterns TEXT NOT NULL DEFAULT '*',
      ADD COLUMN priority INTEGER NOT NULL DEFAULT 0;

  -- 2. Stores: WhatsApp contact phone for post-checkout coordination
  ALTER TABLE stores
      ADD COLUMN whatsapp_phone VARCHAR(50);

  -- 3. Orders: MercadoPago identifiers, public access token & payment timestamp
  ALTER TABLE orders
      ADD COLUMN mp_preference_id VARCHAR(100),
      ADD COLUMN mp_payment_id VARCHAR(100),
      ADD COLUMN public_access_token VARCHAR(64) NOT NULL DEFAULT '',
      ADD COLUMN paid_at TIMESTAMPTZ,
      ADD CONSTRAINT uq_orders_store_mp_payment_id UNIQUE (store_id, mp_payment_id);

  -- 4. Merchant Ledger Entries: strict database-level idempotency per order & merchant
  CREATE UNIQUE INDEX uq_ledger_order_merchant_sale
      ON merchant_ledger_entries (order_id, merchant_id, entry_type)
      WHERE order_id IS NOT NULL AND entry_type = 'SALE_CREDIT';
  ```
- **Rationale**:
  - `UNIQUE (store_id, mp_payment_id)` en PostgreSQL permite múltiples `NULL` (para órdenes aún no pagadas) e impide que un mismo pago de MercadoPago se asocie a dos órdenes de la tienda.
  - El índice único parcial `uq_ledger_order_merchant_sale` garantiza a nivel motor que ningún reintento concurrente de webhook pueda duplicar el crédito de venta (`SALE_CREDIT`) de un emprendedor para una misma orden, sin restringir futuros ajustes manuales (`MANUAL_ADJUSTMENT`) o liquidaciones (`PAYOUT_DEBIT` con `order_id IS NULL`).
  - `orders.status` en `V1` fue definido como `VARCHAR(30) NOT NULL` sin `CHECK` constraint restrictivo, por lo que agregar `PAID_PENDING_DISPATCH` y `PAID_STOCK_CONFLICT` al enum `OrderStatus` es 100% compatible sin recrear constraints.
- **Alternativas consideradas**: Guardar `mp_payment_id` y `public_access_token` dentro de un JSONB en `orders`; descartado porque impide constraints `UNIQUE` directos y dificulta el tipado fuerte en JPA.

### 2. Algoritmo Determinístico de Estimación por Código Postal (`ZipCodePatternMatcher`)
- **Decisión**:
  - Normalizar el `zipCode` de entrada extrayendo sus dígitos numéricos (ej. `"C1425"`, `"5000"`, `"X5000ABC"` -> `"1425"`, `"5000"`, `"5000"`). Si no contiene entre 1 y 8 dígitos, rechazar con `400 Bad Request`.
  - Cada `ShippingZone` activa de la tienda define `zipCodePatterns` como una lista separada por comas de tokens:
    1. **Exacto (`EXACT`, especificidad = 4)**: número exacto, ej. `5000` o `5105`.
    2. **Rango numérico (`RANGE`, especificidad = 3)**: `inicio-fin`, ej. `5000-5099` (compara `int zip >= start && zip <= end`).
    3. **Prefijo (`PREFIX`, especificidad = 2)**: dígitos seguidos de `*`, ej. `50*` (desempata por longitud del prefijo).
    4. **Comodín general (`WILDCARD`, especificidad = 1)**: `*` (ej. zona `"Resto del País"`).
  - Entre todas las zonas activas que coinciden con el `zipCode`, se selecciona la ganadora ordenando por:
    1. Mayor `priority` configurada en la zona (`priority DESC`).
    2. Mayor especificidad del patrón que hizo match (`specificity DESC`).
    3. Menor `price` (`price ASC`) y `createdAt ASC` como desempate determinístico.
- **Rationale**: Permite a Milagros configurar reglas simples e intuitivas (`"5000-5099"` con `priority = 100` para Córdoba Capital, `"5100-5999"` con `priority = 50` para Interior de Córdoba y `"*"` con `priority = 1` para Resto del País) sin expresiones regulares propensas a error.
- **Alternativas consideradas**: Expresiones regulares (Regex) editables por el admin; descartado por riesgo de errores de sintaxis y ReDoS.

### 3. Orquestación del Checkout en 3 Fases (Sin Locks DB durante HTTP)
- **Decisión**: Dividir el checkout en un orquestador sin `@Transactional` (`PublicCheckoutService`) que delega las operaciones de base de datos en un componente transaccional separado (`CheckoutTxService`):
  ```text
  +-----------------------------------------------------------------------------+
  |           ORQUESTACION DE CHECKOUT EN 3 FASES (CERO LOCKS EN HTTP)          |
  +-----------------------------------------------------------------------------+

   [PublicCheckoutController] (@RequireOnlineStoreOpen)
               |
               v
   [PublicCheckoutService.checkout(store, request)]  (SIN @Transactional)
               |
               +---> FASE 1: checkoutTxService.reserveStockAndCreatePendingOrder(...)
               |     [@Transactional]
               |     1. Ordena productIds deduplicados por UUID ASC.
               |     2. ProductRepository.findAllByStoreIdAndIdInForUpdate(...)
               |        (SELECT ... FROM products WHERE store_id=? AND id IN (?)
               |         ORDER BY id ASC FOR UPDATE).
               |     3. Valida existencia, is_active=true, channel_visibility IN
               |        (BOTH, WEB_ONLY) y stock_available >= quantity.
               |     4. Mueve stock: stock_available -= qty; stock_reserved += qty.
               |     5. Obtiene StoreMerchant.commissionPercentage por merchant_id:
               |        - subtotal = unitPrice * qty
               |        - storeCommission = (subtotal * commPct / 100).setScale(2, HALF_UP)
               |        - merchantEarning = subtotal - storeCommission
               |     6. Si fulfillmentType == SHIPPING y viene zipCode, evalua
               |        ShippingEstimationService (informativo en shipping_amount).
               |     7. Regla contable: total_amount = subtotal_amount.
               |     8. Genera orderNumber ("WEB-yyyyMMdd-XXXX") y publicAccessToken
               |        (SecureRandom 24 bytes -> 48 hex chars).
               |     9. Persiste Order (PENDING_PAYMENT, expiresAt = now + TTL)
               |        + OrderItems y HACE COMMIT (libera locks FOR UPDATE!).
               |
               +---> FASE 2: paymentGatewayPort.createPreference(command)
               |     [Llamada HTTP via RestClient a MercadoPago - SIN lock de DB]
               |     connectTimeout = 5s | readTimeout = 10s
               |     * Exito ----> FASE 3A: checkoutTxService.attachPreferenceId(...)
               |                   [@Transactional] Guarda mp_preference_id -> 201 Created
               |     * Error/Timeout -> FASE 3B: checkoutTxService.compensateFailedCheckout(...)
               |                   [@Transactional] Lock Order + Products FOR UPDATE,
               |                   devuelve stock_reserved -> stock_available,
               |                   marca Order = CANCELLED -> Lanza PaymentGatewayException (502)
  ```
- **Rationale**: Si MercadoPago demora 8 segundos en responder, las conexiones de HikariCP y los locks de fila en `products` ya fueron liberados al terminar la Fase 1 (< 15 ms). Si MercadoPago falla, la Fase 3B revierte inmediatamente la reserva para que la pieza única vuelva a estar disponible al instante.
- **Alternativas consideradas**: Mantener una única transacción `@Transactional` y hacer rollback si MercadoPago falla; descartado porque retener `SELECT ... FOR UPDATE` durante llamadas HTTP externas agota el pool de conexiones bajo latencia de red.

### 4. Integración con MercadoPago vía `RestClient` Nativo (`PaymentGatewayPort`)
- **Decisión**:
  - Definir la interfaz de dominio `PaymentGatewayPort` en `com.miliuna.api.order.gateway`:
    - `PreferenceResult createPreference(CreatePreferenceCommand command)`
    - `PaymentInfoResult getPaymentInfo(String paymentId)`
  - Implementar `MercadoPagoRestClientAdapter` usando `org.springframework.web.client.RestClient` configurado con `SimpleClientHttpRequestFactory` (`connectTimeout` y `readTimeout` desde `MercadoPagoProperties` bajo `app.mercadopago.*`):
    - `POST {baseUrl}/checkout/preferences` con header `Authorization: Bearer {accessToken}`, `external_reference = order.getId().toString()`, `items` (o ítem consolidado / lista de ítems cuyos precios unitarios suman exactamente `order.totalAmount`), `expires = true`, `expiration_date_from`, `expiration_date_to` (en ISO-8601 `OffsetDateTime` UTC), `back_urls` (`success`, `failure`, `pending` apuntando a `{frontendBaseUrl}/checkout/return?orderNumber={orderNumber}&token={publicAccessToken}`) y `notification_url = {webhookBaseUrl}/api/v1/public/webhooks/mercadopago`.
    - `GET {baseUrl}/v1/payments/{paymentId}` devolviendo `{ paymentId, status, externalReference, transactionAmount, currencyId }`.
- **Rationale**: Cero dependencias externas conflictivas con Spring Boot 4.1.2, soporte directo de `MockRestServiceServer` en tests unitarios y posibilidad de reemplazar el bean con `@MockitoBean` en tests de integración.

### 5. Seguridad Dual del Webhook, Idempotencia y Pagos Tardíos
- **Decisión**:
  1. **Extracción del `paymentId` y filtrado temprano de `topic/type`**: MercadoPago puede enviar notificaciones con body JSON `{"action":"payment.created","type":"payment","data":{"id":"123456"}}`, eventos `merchant_order` o query params `?data.id=123456&type=payment` (o `?id=123456&topic=payment`). Si `type` / `topic` no es `"payment"` (o si no hay `paymentId` tras evaluar un ping no-payment), el controlador/servicio responde inmediatamente `200 OK` (no-op) sin consultar `GET /v1/payments/{id}`.
  2. **Validación HMAC-SHA256 (`MercadoPagoSignatureValidator`)**:
     - Si `app.mercadopago.webhook-signature-verification-enabled=true` (default `true`):
       - Extraer `ts` y `v1` del header `x-signature` (formato `ts=...,v1=...`) y el header `x-request-id`.
       - Si falta `x-signature`, `ts`, `v1` o `webhookSecret` está vacío -> lanzar `WebhookAuthenticationException` (`HTTP 401 Unauthorized`).
       - Construir el manifest oficial:
         - Si `x-request-id` está presente: `"id:" + dataId + ";request-id:" + requestId + ";ts:" + ts + ";"` (y soportar variante sin `request-id` si no fue enviado).
       - Calcular `HmacSHA256(webhookSecret, manifest)` en hexadecimal minúscula y comparar con `MessageDigest.isEqual(expectedHexBytes, receivedV1Bytes)`.
  3. **Verificación Server-to-Server fuera de transacción**:
     - Llamar a `paymentGatewayPort.getPaymentInfo(paymentId)`.
     - Parsear `externalReference` como `UUID orderId` y cargar la orden (lectura rápida inicial) para validar que exista.
     - Validar que `currencyId` sea `"ARS"` y que `transactionAmount.compareTo(order.getTotalAmount()) == 0`. Si no coinciden, lanzar `BusinessConflictException` (`HTTP 409 Conflict`).
  4. **Transición Transaccional Idempotente (`WebhookOrderTxService`) y Notificación Post-Commit con DTO Inmutable**:
     - Abrir `@Transactional` y bloquear la orden con `orderRepository.findByIdForUpdate(orderId)`.
     - **Idempotencia**:
       - Si `order.getStatus() == PAID_PENDING_DISPATCH || order.getStatus() == PAID_STOCK_CONFLICT`: devolver `Optional.empty()` (`200 OK` no-op).
       - Si `paymentId.equals(order.getMpPaymentId())` y la orden ya está en estado terminal (`CANCELLED`): devolver `Optional.empty()` (`200 OK` no-op).
     - Bloquear los productos de `order_items` ordenados por `id ASC` (`productRepository.findAllByStoreIdAndIdInForUpdate`).
     - **Si `payment.status == "approved"`**:
       - **Sobre `PENDING_PAYMENT`**:
         - Por cada ítem: `product.stockReserved -= item.quantity`.
         - Actualizar `order.status = PAID_PENDING_DISPATCH`, `order.mpPaymentId = paymentId`, `order.paidAt = Instant.now()`.
         - Insertar asientos `SALE_CREDIT` agrupados por `merchant_id` (suma de `item.merchantEarningAmount` > 0) verificando `!ledgerRepository.existsByOrderIdAndMerchantIdAndEntryType(...)`.
         - Construir y retornar `Optional.of(OrderPaidNotificationPayload)` (record Java inmutable con `orderId`, `storeId`, `orderNumber`, `status`, `mpPaymentId`, `totalAmount`, `customerName`, `customerPhone`, `fulfillmentType` e ítems snapshot).
       - **Sobre `EXPIRED` (Pago Tardío)**:
         - Verificar si **todos** los productos tienen `product.stockAvailable >= item.quantity`.
         - **Caso 3A (Hay stock disponible)**: descontar `product.stockAvailable -= item.quantity`, pasar `order.status = PAID_PENDING_DISPATCH`, guardar `mpPaymentId` y `paidAt`, insertar asientos `SALE_CREDIT` en `merchant_ledger_entries` y retornar `Optional.of(OrderPaidNotificationPayload)`.
         - **Caso 3B (Falta stock en al menos un producto)**: **no** modificar stock ni insertar en `merchant_ledger_entries`; pasar `order.status = PAID_STOCK_CONFLICT`, guardar `mpPaymentId` y `paidAt`, anexar nota de conflicto en `order.notes` y hacer commit devolviendo `Optional.empty()` (`200 OK`).
     - **Si `payment.status IN ("rejected", "cancelled")` sobre `PENDING_PAYMENT`**:
       - Devolver `product.stockReserved -= item.quantity` y `product.stockAvailable += item.quantity`.
       - Actualizar `order.status = CANCELLED` y `order.mpPaymentId = paymentId`, retornando `Optional.empty()`.
     - **Disparo de Notificación Fuera de Transacción (Post-Commit)**:
       - Una vez que `WebhookOrderTxService` retorna y la transacción de PostgreSQL ya hizo commit (liberando todos los locks `FOR UPDATE`), `MercadoPagoWebhookService` verifica si el `Optional<OrderPaidNotificationPayload>` está presente e invoca `orderNotificationPort.notifyOrderPaid(payload)` dentro de un bloque `try/catch` seguro. Al usar un DTO inmutable (`OrderPaidNotificationPayload`) en vez de la entidad JPA `Order`, se evita cualquier riesgo de `LazyInitializationException` con `spring.jpa.open-in-view=false`.

### 6. Job de Expiración TTL con `FOR UPDATE SKIP LOCKED` y `REQUIRES_NEW`
- **Decisión**:
  - `OrderReservationExpirationScheduler` está anotado con `@ConditionalOnProperty(name = "app.checkout.expiration-job-enabled", havingValue = "true", matchIfMissing = true)` y su método `@Scheduled(fixedDelayString = "${app.checkout.expiration-job-interval-ms:60000}")` busca los IDs de órdenes candidatos cuya `status = 'PENDING_PAYMENT'` y `reservation_expires_at < (now - gracePeriod)`. En el perfil/base de tests de integración (`AbstractIntegrationTest`), se configura `app.checkout.expiration-job-enabled=false` para que el scheduler no corra en segundo plano durante `EcommerceCheckoutIntegrationTest` o `MercadoPagoWebhookAndLedgerIntegrationTest`, e invocando el método de expiración directamente en el test `6.3`.
  - Por cada `orderId` candidato, invoca `orderExpirationTxService.expireOrderIsolated(orderId)` anotado con `@Transactional(propagation = Propagation.REQUIRES_NEW)`:
    - Ejecuta consulta nativa `SELECT * FROM orders WHERE id = :id AND status = 'PENDING_PAYMENT' FOR UPDATE SKIP LOCKED`.
    - Si la fila ya fue tomada por un webhook en curso o ya cambió de estado, retorna `false` sin bloquearse.
    - Bloquea los `products` de la orden por `id ASC FOR UPDATE`, devuelve `stock_reserved -> stock_available` y cambia `order.status = EXPIRED`.

### 7. Estructura de Paquetes Nuevos y Modificados
```text
com.miliuna.api
├── ApiApplication.java                              # + Configuracion de Scheduling
├── common/
│   ├── config/
│   │   └── SchedulingConfig.java                    # @EnableScheduling condicional (app.scheduling.enabled)
│   ├── exception/
│   │   ├── PaymentGatewayException.java             # -> HTTP 502 Bad Gateway (ProblemDetail espanol)
│   │   ├── WebhookAuthenticationException.java      # -> HTTP 401 Unauthorized (ProblemDetail espanol)
│   │   └── GlobalExceptionHandler.java              # + handlers para 502 y 401 de webhook
│   └── seed/
│       ├── SeederProperties.java                    # + storeWhatsappPhone
│       └── DataSeeder.java                          # + seed de store.whatsappPhone
├── store/
│   ├── api/
│   │   ├── AdminShippingZoneController.java         # CRUD /api/v1/admin/shipping-zones
│   │   ├── PublicShippingController.java            # GET /api/v1/public/shipping/estimate
│   │   └── dto/
│   │       ├── CreateShippingZoneRequest.java
│   │       ├── UpdateShippingZoneRequest.java
│   │       ├── AdminShippingZoneResponse.java
│   │       └── ShippingEstimateResponse.java
│   ├── domain/
│   │   ├── Store.java                               # + whatsappPhone
│   │   ├── ShippingZone.java                        # + zipCodePatterns, + priority
│   │   └── ShippingZoneRepository.java              # + findByStoreIdOrderByPriorityDescNameAsc, findByStoreIdAndActiveTrueOrderByPriorityDesc
│   └── service/
│       ├── ZipCodePatternMatcher.java               # Evaluador EXACT > RANGE > PREFIX > WILDCARD
│       └── ShippingZoneService.java
├── catalog/
│   └── domain/
│       └── ProductRepository.java                   # + findAllByStoreIdAndIdInOrderByIdAscForUpdate (@Lock PESSIMISTIC_WRITE)
├── ledger/
│   └── domain/
│       └── MerchantLedgerEntryRepository.java       # + existsByOrderIdAndMerchantIdAndEntryType, findByOrderId
└── order/
    ├── api/
    │   ├── PublicCheckoutController.java            # POST /api/v1/public/checkout (@RequireOnlineStoreOpen)
    │   ├── PublicOrderController.java               # GET /api/v1/public/orders/{orderNumber}?token=...
    │   ├── MercadoPagoWebhookController.java        # POST /api/v1/public/webhooks/mercadopago
    │   └── dto/
    │       ├── CheckoutRequest.java
    │       ├── CheckoutItemRequest.java
    │       ├── CheckoutShippingAddressDto.java
    │       ├── CheckoutResponse.java
    │       ├── PublicOrderStatusResponse.java
    │       ├── PublicOrderItemResponse.java
    │       └── MercadoPagoWebhookPayload.java
    ├── config/
    │   ├── CheckoutProperties.java                  # reservationTtlMinutes (15), expirationGraceSeconds (120), frontendBaseUrl, webhookBaseUrl
    │   └── MercadoPagoProperties.java               # baseUrl, accessToken, webhookSecret, webhookSignatureVerificationEnabled, connectTimeout, readTimeout
    ├── domain/
    │   ├── Order.java                               # + mpPreferenceId, mpPaymentId, publicAccessToken, paidAt
    │   ├── OrderStatus.java                         # + PAID_PENDING_DISPATCH, + PAID_STOCK_CONFLICT
    │   └── OrderRepository.java                     # + findByIdForUpdate, findExpiredPendingOrderIds, lockPendingOrderSkipLocked
    ├── gateway/
    │   ├── PaymentGatewayPort.java
    │   ├── CreatePreferenceCommand.java
    │   ├── PreferenceResult.java
    │   ├── PaymentInfoResult.java
    │   ├── MercadoPagoRestClientAdapter.java
    │   └── MercadoPagoSignatureValidator.java
    ├── job/
    │   ├── OrderReservationExpirationScheduler.java
    │   └── OrderExpirationTxService.java
    ├── notification/
    │   ├── OrderNotificationPort.java
    │   ├── LoggingOrderNotificationAdapter.java
    │   └── WhatsappLinkBuilder.java
    └── service/
        ├── PublicCheckoutService.java               # Orquestador 3 fases (sin @Transactional)
        ├── CheckoutTxService.java                   # Transacciones Fase 1, Fase 3A y Fase 3B
        ├── MercadoPagoWebhookService.java           # Validacion dual + delegacion a WebhookOrderTxService
        ├── WebhookOrderTxService.java               # Procesamiento transaccional idempotente y ledger
        └── PublicOrderQueryService.java             # Consulta con MessageDigest.isEqual + WhatsappLinkBuilder
```

## Risks / Trade-offs

- **[Ejecución de `@Scheduled` durante tests de integración]** → *Mitigación*: Controlar el scheduler con `@ConditionalOnProperty(name = "app.checkout.expiration-job-enabled", havingValue = "true", matchIfMissing = true)` y fijar `app.checkout.expiration-job-enabled=false` en `AbstractIntegrationTest`, invocando directamente el método de expiración en el test `6.3` para evitar que corra en background y venza órdenes durante otros tests.
- **[Deadlocks entre Checkout, Webhook y Job de Expiración]** → *Mitigación*: Estandarizar una jerarquía única de bloqueo pesimista en todas las transacciones: primero `Order` (si ya existe) y luego `Products` siempre ordenados estrictamente por `id ASC`.
- **[Asiento en `merchant_ledger_entries` con `amount == 0`]** → *Mitigación*: `V1` define `CHECK (amount <> 0)` en `merchant_ledger_entries`. Si un ítem tuviera precio `0.00` o comisión `100%` resultando en `merchant_earning_amount == 0.00`, `WebhookOrderTxService` solo inserta el asiento `SALE_CREDIT` si la suma neta agrupada del emprendedor es estrictamente `> 0.00`.

## Migration Plan

1. Al iniciar la aplicación, Flyway ejecuta automáticamente `V3__add_checkout_shipping_patterns_and_mp_fields.sql` sobre PostgreSQL 16.
2. Hibernate valida las entidades `Store`, `ShippingZone`, `Order` y `MerchantLedgerEntry` con `ddl-auto=validate`.
3. `DataSeeder` puebla de forma idempotente `store.whatsappPhone` en la tienda por defecto si aún es `null`.
