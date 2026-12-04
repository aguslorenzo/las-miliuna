# pos-product-search-and-in-store-sales Specification

## Purpose

Define la búsqueda rápida de productos habilitados para mostrador POS y el registro atómico de ventas presenciales inmediatas en tienda, incluyendo control de concurrencia sobre inventario, cálculo de comisiones y acreditación neta en cuenta corriente de emprendedores.

## Requirements

### Requirement: POS Quick Product Search
`GET /api/v1/admin/pos/products` (`ROLE_ADMIN`) MUST listar productos activos de la tienda con visibilidad `BOTH` o `POS_ONLY` (excluyendo `WEB_ONLY`), filtrables por `sku` normalizado exacto, texto `q` (`sku`/`name`) y `merchantId`, devolviendo precio, stock, `stockSemaphore`, `merchantName` e `imageUrl`.

#### Scenario: Busqueda POS excluye productos WEB_ONLY e inactivos
- **WHEN** un administrador consulta `GET /api/v1/admin/pos/products` en una tienda con productos `BOTH`, `POS_ONLY`, `WEB_ONLY` e inactivos
- **THEN** la respuesta `HTTP 200 OK` incluye únicamente los productos activos con visibilidad `BOTH` o `POS_ONLY` y calcula su `stockSemaphore` (`GREEN`, `YELLOW` o `RED`)

#### Scenario: Busqueda exacta por SKU normalizado y filtro por emprendedor
- **WHEN** un administrador consulta `GET /api/v1/admin/pos/products?sku= t3-001 &merchantId=<id>`
- **THEN** el sistema normaliza el SKU (`T3-001`) y devuelve el producto coincidente perteneciente a ese emprendedor y tienda

### Requirement: Immediate In-Store POS Sale Registration
`POST /api/v1/admin/pos/sales` (`ROLE_ADMIN`) MUST registrar ventas presenciales (`CASH`, `CARD`, `TRANSFER_QR`) bloqueando productos por `id ASC` (`SELECT ... FOR UPDATE`), validando stock y visibilidad `BOTH`/`POS_ONLY`, descontando `stock_available`, creando la orden `IN_STORE`/`COMPLETED` (`POS-...`) y acreditando `SALE_CREDIT` neto con `created_by_user_id`.

#### Scenario: Venta presencial exitosa con descuento directo de stock y acreditacion neta
- **WHEN** un administrador envía `POST /api/v1/admin/pos/sales` con método `CASH` y un producto activo `BOTH` (`unitPrice = 10000.00`, `stockAvailable = 3`, comisión emprendedor `10%`, `quantity = 2`)
- **THEN** el sistema responde `HTTP 201 Created` con `orderNumber` prefijado `POS-`, `channel = IN_STORE`, `status = COMPLETED`, `paidAt` poblado, reduce `stockAvailable` a `1` (sin modificar `stockReserved`) e inserta un `SALE_CREDIT` en `merchant_ledger_entries` por `18000.00` con `created_by_user_id` del administrador

#### Scenario: Rechazo de venta presencial por stock insuficiente o producto WEB_ONLY
- **WHEN** un administrador intenta vender por `POST /api/v1/admin/pos/sales` una cantidad mayor a `stockAvailable` o un producto con visibilidad `WEB_ONLY`
- **THEN** el sistema rechaza la operación con `HTTP 409 Conflict` (`ProblemDetail` en español) sin descontar stock ni crear orden ni asientos en el ledger

#### Scenario: Rechazo de metodo de pago no permitido en caja POS
- **WHEN** un administrador envía `POST /api/v1/admin/pos/sales` con `paymentMethod = MERCADOPAGO`
- **THEN** el sistema rechaza la solicitud con `HTTP 400 Bad Request` (`ProblemDetail` en español)

### Requirement: POS Availability During Paused Online Store Mode
Los endpoints de `/api/v1/admin/pos/**` y `/api/v1/admin/orders/**` MUST operar normalmente sin verse bloqueados por el modo operativo `POS_OPEN_WEB_PAUSED` de la tienda.

#### Scenario: Operacion normal de caja POS con la tienda web pausada
- **WHEN** la tienda se encuentra en `operational_mode = POS_OPEN_WEB_PAUSED` y un administrador consulta `GET /api/v1/admin/pos/products` y registra una venta en `POST /api/v1/admin/pos/sales`
- **THEN** ambas operaciones se completan con éxito sin devolver `HTTP 503 Service Unavailable`
