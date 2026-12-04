# Design

## Context

Ver [proposal.md](proposal.md) para la motivación y alcance. El backend ya cuenta con el esquema `V1`–`V3` (entidades `Store`, `Product`, `Order`, `OrderItem`, `MerchantLedgerEntry`), seguridad JWT `ROLE_ADMIN` sobre `/api/v1/admin/**`, interceptor de `operational_mode` restringido exclusivamente a `/api/v1/public/**` (`WebMvcConfig`), y la lógica de checkout web (`CheckoutTxService`), webhooks (`WebhookOrderTxService`) y expiración por TTL (`OrderExpirationTxService` filtrando estrictamente `PENDING_PAYMENT`).

Este diseño define cómo introducir la operación diaria de mostrador (`pos`), reservas de IG Live y gestión operativa de órdenes (`order`) manteniendo consistencia contable y concurrencia segura entre Web y POS.

## Goals / Non-Goals

**Goals:**
- Unificar en servicios compartidos la matemática de comisiones (`HALF_UP`), generación de `order_number` y acreditación/reversa idempotente del ledger entre Web (Spec 2) y POS/IG Live (Spec 3).
- Garantizar ausencia de deadlocks y overselling mediante bloqueo pesimista (`SELECT ... FOR UPDATE`) determinístico en todas las mutaciones de inventario y órdenes.
- Preservar la inmutabilidad del libro mayor (`merchant_ledger_entries`) en anulaciones usando contra-asientos `SALE_REVERSAL` auditados con `created_by_user_id`.
- Asegurar aislamiento multi-tenant estricto en todas las consultas y mutaciones Admin vía `StoreContextResolver.resolveAdminStoreId()`.

**Non-Goals:**
- Auto-expiración por scheduler de reservas `RESERVED_IG_LIVE` (su vencimiento es informativo y la cancelación es siempre manual).
- Reembolsos automáticos vía API de MercadoPago o reversas automáticas de órdenes `WEB` ya completadas.
- Dashboard financiero, cuotas de alquiler (`merchant_fees`), liquidaciones (`PAYOUT_DEBIT`) o ajustes manuales de ledger (Spec 4).

## Decisions

### 1. Evolución de esquema `V4` con `SALE_REVERSAL` dedicado e idempotencia DB-level
- **Decisión:** Crear `V4__add_ledger_sale_reversal_and_order_channel_index.sql` que reemplaza `chk_ledger_entry_type` para incluir `'SALE_REVERSAL'`, crea `uq_ledger_order_merchant_reversal` (`WHERE order_id IS NOT NULL AND entry_type = 'SALE_REVERSAL'`) y agrega `idx_orders_store_channel_created (store_id, channel, created_at DESC)`.
- **Alternativa considerada:** Reutilizar `MANUAL_ADJUSTMENT` con monto negativo sin migración `V4`.
- **Justificación:** Separar `SALE_REVERSAL` de `MANUAL_ADJUSTMENT` evita ambigüedad en los reportes de Spec 4 y replica la garantía DB-level que `V3` ya impone para `SALE_CREDIT`, previniendo dobles contra-asientos incluso ante condiciones de carrera.

### 2. Extracción de servicios compartidos con Spec 2
- **Decisión:** Extraer tres componentes reutilizables y refactorizar `CheckoutTxService` y `WebhookOrderTxService` para delegar en ellos:
  - `order.service.OrderNumberGenerator`: genera `<PREFIX>-yyyyMMdd-<HEX6>` (con fallback a 8 hex de UUID tras 10 intentos) verificando unicidad por `(storeId, orderNumber)`. Prefijos: `WEB`, `POS`, `IGL`.
  - `order.service.OrderPricingService`: carga comisiones de `StoreMerchant` para los `merchantIds` involucrados, calcula `lineSubtotal`, `storeCommission` (`HALF_UP` a escala 2) y `merchantEarning`, y construye la lista de `OrderItem` snapshots + `subtotalAmount`.
  - `ledger.service.MerchantLedgerService`: centraliza `creditSaleForOrder(order, items, actorUserId, descriptionContext)` y `reverseSaleForOrder(order, items, actorUserId, reason)`. `reverseSaleForOrder` verifica previamente que exista `SALE_CREDIT` para `(orderId, merchantId)` (evitando contra-asientos huérfanos) y que no exista ya `SALE_REVERSAL`, insertando `-netAmount` con `created_by_user_id`.
- **Alternativa considerada:** Duplicar cálculo y ledger dentro del paquete `pos`.
- **Justificación:** Elimina divergencias contables entre canales y facilita futuras extensiones del ledger en Spec 4.

### 3. Orden de bloqueos pesimistas (Anti-Deadlock)
- **Decisión:** En operaciones que bloquean una orden existente y sus productos (`confirm-payment`, `cancel`), adquirir siempre el lock en el orden:
  1. `Order` vía `OrderRepository.findByIdAndStoreIdForUpdate(orderId, storeId)` (lock pesimista + verificación multi-tenant en una sola query).
  2. `Products` vía `ProductRepository.findAllByStoreIdAndIdInOrderByIdAscForUpdate(storeId, sortedProductIds)` (ordenados por `id ASC` usando `TreeMap`).
  En operaciones que crean una nueva orden (`POST /pos/sales`, `POST /pos/reservations`), consolidar cantidades duplicadas por `productId` en un `TreeMap<UUID, Integer>` antes de bloquear `Products` por `id ASC`.
- **Justificación:** Mantiene el mismo orden de adquisición que `WebhookOrderTxService` y `OrderExpirationTxService`, evitando deadlocks entre ventas POS, reservas IG Live, webhooks de MercadoPago y el scheduler web.

### 4. Organización modular (`pos` vs `order`) y contratos HTTP
- **Paquete `pos`** (`/api/v1/admin/pos/**`):
  - `PosProductController` + `PosProductQueryService`: usa `ProductSpecifications.forPosSearch(storeId, normalizedSku, q, merchantId)` (reutilizando `SkuNormalizer` para el parámetro `sku`) con `isActive = true` y `channelVisibility IN (BOTH, POS_ONLY)`, mapeando `merchantName` desde `MerchantRepository` y `StockSemaphore.calculate(...)`.
  - `PosOrderController` + `PosSaleService` (`POST /sales`) + `PosReservationService` (`POST /reservations`).
- **Paquete `order`** (`/api/v1/admin/orders/**`):
  - `OrderRepository` extiende `JpaSpecificationExecutor<Order>` y agrega `findByIdAndStoreIdForUpdate` y `findByIdAndStoreId`.
  - `OrderSpecifications.forAdminInbox(storeId, channel, status, q, from, to)` para `GET /api/v1/admin/orders`.
  - `AdminOrderController` + `AdminOrderQueryService` (`GET`, `GET /{orderId}`) + `AdminOrderOperationService` (`PATCH /{orderId}/status`, `POST /{orderId}/confirm-payment`, `POST /{orderId}/cancel`).
- **Contexto Admin:** `StoreContextResolver.resolveAdminUserId()` lee `jwt.getSubject()` y lo parsea como `UUID` (lanzando `AccessDeniedException` si falta o es inválido), alimentando `created_by_user_id` en el ledger.
- **Modo operativo:** Ningún controller bajo `/api/v1/admin/**` lleva `@RequireOnlineStoreOpen` (y `WebMvcConfig` ya restringe el interceptor a `/api/v1/public/**`).

### 5. Reglas de transición de estado y `PAID_STOCK_CONFLICT`
- **Decisión:** Implementar una tabla explícita de transiciones permitidas en `AdminOrderOperationService`:
  - `PAID_PENDING_DISPATCH -> READY_FOR_PICKUP | SHIPPED | COMPLETED`
  - `READY_FOR_PICKUP -> COMPLETED`
  - `SHIPPED -> COMPLETED`
  - `PAID_STOCK_CONFLICT -> CANCELLED | COMPLETED` (sin mutar stock ni insertar asientos en el ledger; solo actualiza estado y anexa la nota operativa).
- Para `POST /confirm-payment`: `immediatePickup == true` requiere `fulfillmentType == STORE_PICKUP` (si se envía `immediatePickup = true` con `SHIPPING`, responder `400 Bad Request`).

## Risks / Trade-offs

- **[Riesgo] Regresión en flujos de Spec 2 al refactorizar `CheckoutTxService` y `WebhookOrderTxService`** → Mitigación: mantener exactamente las firmas públicas y mensajes/formatos de descripción existentes, y ejecutar toda la suite de integración de Spec 2 con Testcontainers tras el refactor.
- **[Riesgo] `stock_reserved` desfasado al confirmar/cancelar una reserva si hubiera intervención manual previa** → Mitigación: validar defensivamente en `confirm-payment` y `cancel` (`Math.min` o chequeo explícito contra `stock_reserved >= qty`, igual que en `WebhookOrderTxService` / `OrderExpirationTxService`) para nunca violar `chk_products_stock`.
- **[Riesgo] Búsqueda `q` en `GET /api/v1/admin/orders` con volúmenes grandes** → Mitigación: paginación obligatoria (`Pageable`, default `size=20`, sort `createdAt DESC`) y soporte del índice compuesto `idx_orders_store_channel_created` junto a `idx_orders_store_status_created`.

## Migration Plan

1. Aplicar `V4__add_ledger_sale_reversal_and_order_channel_index.sql` vía Flyway al iniciar la aplicación (operación online y retrocompatible sobre PostgreSQL 16: `ALTER TABLE ... DROP CONSTRAINT / ADD CONSTRAINT` + creación de índices).
2. Rollback: dado que `V4` solo amplía el `CHECK` constraint y agrega índices nuevos, un rollback de aplicación no rompe datos previos siempre que no se hayan insertado filas `SALE_REVERSAL`.
