# Proposal

## Why

Con el catálogo multi-emprendedor (Spec 1) y el e-commerce con MercadoPago (Spec 2) ya operativos, el local físico necesita operar su caja diaria, gestionar reservas en vivos de Instagram/WhatsApp sin perder piezas únicas por ventas simultáneas y administrar el ciclo completo de despacho y anulaciones desde el panel Admin — incluso cuando la tienda online se encuentra pausada (`POS_OPEN_WEB_PAUSED`).

## What Changes

- **Evolución de esquema (`V4`) y contexto Admin:**
  - Migración `V4__add_ledger_sale_reversal_and_order_channel_index.sql` para incorporar `SALE_REVERSAL` en `merchant_ledger_entries`, agregar el índice único parcial `uq_ledger_order_merchant_reversal` (idempotencia de contra-asientos) y agregar `idx_orders_store_channel_created` en `orders`.
  - Nuevo valor `LedgerEntryType.SALE_REVERSAL` y helper `StoreContextResolver.resolveAdminUserId()` (claim `sub` del JWT) para auditar `created_by_user_id` en los asientos contables generados por el Admin.
- **Extracción de servicios compartidos con Spec 2 (sin regresiones):**
  - `OrderPricingService` (cálculo unificado de comisiones `HALF_UP` y snapshots de `OrderItem`), `OrderNumberGenerator` (prefijos `WEB-`, `POS-`, `IGL-`) y `MerchantLedgerService` (`creditSaleForOrder` y `reverseSaleForOrder` idempotentes).
  - Refactor de `CheckoutTxService` y `WebhookOrderTxService` para delegar en dichos servicios compartidos.
- **Caja POS Presencial (`/api/v1/admin/pos/**`, `ROLE_ADMIN`, sin `@RequireOnlineStoreOpen`):**
  - `GET /api/v1/admin/pos/products`: búsqueda rápida por SKU normalizado exacto o texto libre `q` (`sku`/`name`) con filtro opcional `merchantId`, restringida a `is_active = true` y `channel_visibility IN ('BOTH', 'POS_ONLY')`.
  - `POST /api/v1/admin/pos/sales`: venta presencial inmediata (`CASH`, `CARD`, `TRANSFER_QR`) con `SELECT ... FOR UPDATE` ordenado por `id ASC`, descuento directo de `stock_available`, orden `IN_STORE` / `COMPLETED` (`POS-...`) y acreditación `SALE_CREDIT` neta.
- **Reservas de IG Live / WhatsApp y confirmación de cobro:**
  - `POST /api/v1/admin/pos/reservations`: reserva de piezas (`stock_available -> stock_reserved`) con identificación del cliente (`customerIgHandle` o `customerName`), orden `ONLINE_IG_LIVE` / `RESERVED_IG_LIVE` (`IGL-...`), `payment_method = null`, `reservationExpiresAt` opcional e informativo (sin auto-cancelación por el scheduler web) y sin impacto en el ledger.
  - `POST /api/v1/admin/orders/{orderId}/confirm-payment`: cobro de reserva (`CASH`, `CARD`, `TRANSFER_QR`), descuento definitivo de `stock_reserved`, transición a `COMPLETED` (si `immediatePickup = true` con `STORE_PICKUP`) o `PAID_PENDING_DISPATCH`, y acreditación `SALE_CREDIT` neta.
- **Bandeja operativa de órdenes Admin, transiciones de estado y cancelaciones/reversas:**
  - `GET /api/v1/admin/orders`: listado paginado con filtros (`channel`, `status`, `q`, `from`, `to`) y flag calculado `isReservationOverdue`.
  - `GET /api/v1/admin/orders/{orderId}`: detalle completo de la orden con ítems, datos de contacto/envío, `mpPaymentId`, notas e `isReservationOverdue`.
  - `PATCH /api/v1/admin/orders/{orderId}/status`: transiciones operativas válidas incluyendo resolución manual de `PAID_STOCK_CONFLICT -> COMPLETED | CANCELLED` (sin modificar stock ni acreditar ledger automáticamente).
  - `POST /api/v1/admin/orders/{orderId}/cancel`: cancelación atómica para `RESERVED_IG_LIVE` (libera `stock_reserved`), `IN_STORE / COMPLETED` y `ONLINE_IG_LIVE / PAID_PENDING_DISPATCH` (devuelve `stock_available` + contra-asiento inmutable negativo `SALE_REVERSAL`).

**Fuera de alcance:** Dashboard de métricas agregadas, gestión de cuotas de alquiler (`merchant_fees`), liquidaciones/pagos a emprendedores (`PAYOUT_DEBIT`) y ajustes manuales arbitrarios de cuenta corriente (pertenecen al Spec 4).

## Capabilities

### New Capabilities
- `pos-product-search-and-in-store-sales`: Búsqueda optimizada de productos vendibles en mostrador y registro atómico de ventas presenciales inmediatas con descuento directo de stock y acreditación neta en cuenta corriente.
- `ig-live-reservations-and-settlement`: Creación de reservas de Instagram Live / WhatsApp con bloqueo de stock reservado (sin auto-expiración web) y confirmación posterior de cobro con acreditación en cuenta corriente.
- `admin-order-operations-and-reversals`: Bandeja operativa paginada y detalle de órdenes Admin, máquina de transiciones de estado (incluyendo resolución manual de conflictos de stock) y cancelación/anulación con devolución de stock y contra-asiento inmutable `SALE_REVERSAL`.

### Modified Capabilities
- `core-database-schema`: Agrega la migración Flyway `V4__add_ledger_sale_reversal_and_order_channel_index.sql` para habilitar `SALE_REVERSAL` con idempotencia DB-level en `merchant_ledger_entries` e indexar órdenes por canal.

## Impact

- **Base de datos:** Nueva migración Flyway `V4__add_ledger_sale_reversal_and_order_channel_index.sql` (compatible con `ddl-auto=validate`).
- **Módulos backend afectados:** `common.context` (`StoreContextResolver`), `ledger.domain` y `ledger.service` (`LedgerEntryType`, `MerchantLedgerService`), `order.domain` y `order.service` (`OrderRepository`, `OrderSpecifications`, `OrderPricingService`, `OrderNumberGenerator`, refactor de `CheckoutTxService` y `WebhookOrderTxService`, nuevos servicios/controllers admin de órdenes), y nuevo paquete `pos` (`api`, `api.dto`, `service`).
- **APIs expuestas:** `GET /api/v1/admin/pos/products`, `POST /api/v1/admin/pos/sales`, `POST /api/v1/admin/pos/reservations`, `GET /api/v1/admin/orders`, `GET /api/v1/admin/orders/{orderId}`, `PATCH /api/v1/admin/orders/{orderId}/status`, `POST /api/v1/admin/orders/{orderId}/confirm-payment`, `POST /api/v1/admin/orders/{orderId}/cancel`.
- **Testing:** Nuevos tests de integración con Testcontainers (`postgres:16-alpine`) + regresión completa de Specs 0, 1 y 2 vía `./gradlew test`.
