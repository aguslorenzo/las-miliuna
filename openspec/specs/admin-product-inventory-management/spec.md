# admin-product-inventory-management Specification

## Purpose
Define la gestión administrativa (`ROLE_ADMIN`) de productos e inventario por tienda bajo `/api/v1/admin/products/**`, incluyendo la normalización idempotente de SKU con el prefijo del emprendedor (`{PREFIX}-{CODE}`), alta manual, edición individual, baja lógica, actualización masiva en lote (`batch`) con concurrencia optimista (`@Version`), listado paginado/filtrable y cálculo del semáforo de stock (`RED`, `YELLOW`, `GREEN`).

## Requirements

### Requirement: Idempotent Merchant SKU Prefix Normalization
Tanto en el alta manual como en la importación CSV, el sistema MUST normalizar el `sku` aplicando `trim().toUpperCase()` y reemplazando espacios internos por `-`. Si el código ya comienza con `"{SKU_PREFIX}-"`, el sistema MUST conservarlo intacto; en caso contrario MUST anteponer automáticamente `"{SKU_PREFIX}-"`. En alta manual, si el SKU resultante ya existe en la tienda, MUST responder `HTTP 409 Conflict` con `ProblemDetail` en español.

#### Scenario: Normalizacion automatica cuando el codigo no incluye el prefijo del emprendedor
- **WHEN** se da de alta un producto con `sku = " c1 "` para un emprendedor cuyo `sku_prefix` es `"T3"`
- **THEN** el producto se persiste con `sku = "T3-C1"`

#### Scenario: Normalizacion idempotente cuando el codigo ya incluye el prefijo del emprendedor
- **WHEN** se da de alta un producto con `sku = "t3-c1"` para un emprendedor cuyo `sku_prefix` es `"T3"`
- **THEN** el producto se persiste con `sku = "T3-C1"` sin duplicar el prefijo (`"T3-T3-C1"`)

### Requirement: Admin Product Manual Creation, Partial Update, Soft Delete and Image Approval Status
El sistema MUST proveer endpoints bajo `/api/v1/admin/products` (`ROLE_ADMIN`) para alta manual (`POST`), edición parcial (`PATCH /{id}`) y baja lógica (`DELETE /{id}` marcando `is_active = false`), validando pertenencia de `merchantId` y `categoryId` a la tienda del admin y asignando `imageStatus = NONE` si `imageUrl` es nulo o `PENDING_APPROVAL` si se provee una `imageUrl` sin estado explícito.

#### Scenario: Alta manual de producto y calculo automatico de estado inicial de imagen
- **WHEN** un administrador envía `POST /api/v1/admin/products` para un emprendedor con prefijo `"T3"`, enviando `sku = "10"`, `name = "Taza Cerámica"`, `unitPrice = 12500.00`, `stockAvailable = 5`, `imageUrl = null`
- **THEN** el sistema persiste el producto con `sku = "T3-10"`, `imageStatus = "NONE"`, `lowStockThreshold = 2`, `isActive = true` y responde `HTTP 201 Created`

#### Scenario: Baja logica de producto
- **WHEN** un administrador ejecuta `DELETE /api/v1/admin/products/{id}` sobre un producto de su tienda
- **THEN** el sistema marca `is_active = false` en el producto y responde `HTTP 200 OK` (o `204 No Content`) conservando el registro en base de datos

### Requirement: Batch Inventory Grid Update with Optimistic Locking
El sistema MUST proveer `PATCH /api/v1/admin/products/batch` (`ROLE_ADMIN`) para actualizar múltiples productos de la tienda en una única transacción (`@Transactional`). Si algún producto no pertenece a la tienda (`404 Not Found`) o presenta una versión `@Version` desactualizada (`409 Conflict` con `errorCode = "CONCURRENCY_CONFLICT"`), el sistema MUST hacer rollback de todo el lote.

#### Scenario: Actualizacion masiva exitosa desde la grilla de inventario
- **WHEN** un administrador envía `PATCH /api/v1/admin/products/batch` con cambios de `unitPrice` y `stockAvailable` para 3 productos válidos de su tienda con su `version` actual
- **THEN** el sistema actualiza los 3 productos en una sola transacción, incrementa su `version` y devuelve la lista actualizada con su nuevo semáforo de stock

#### Scenario: Conflicto de concurrencia en actualizacion por lote hace rollback completo
- **WHEN** un administrador envía `PATCH /api/v1/admin/products/batch` donde el segundo producto tiene un `version` desactualizado
- **THEN** el sistema revierte los cambios de todos los productos del lote y responde `HTTP 409 Conflict` con `ProblemDetail` en español

### Requirement: Paginated Admin Product Listing with Stock Traffic Light Calculation
El sistema MUST proveer `GET /api/v1/admin/products` (`ROLE_ADMIN`) paginado y filtrable por `merchantId`, `categoryId`, `isActive`, `stockSemaphore` (`RED`, `YELLOW`, `GREEN`), `imageStatus` (`NONE`, `PENDING_APPROVAL`, `APPROVED`) y búsqueda `q` (insensible a mayúsculas y tildes sobre `sku` o `name`), incluyendo en cada DTO el campo calculado `stockSemaphore`: `RED` si `stock_available == 0`, `YELLOW` si `0 < stock_available <= low_stock_threshold` y `GREEN` si `stock_available > low_stock_threshold`.

#### Scenario: Calculo del semaforo de stock en el listado administrativo
- **WHEN** el administrador consulta `GET /api/v1/admin/products` y existen tres productos con `low_stock_threshold = 2` y `stock_available` igual a `0`, `2` y `5` respectivamente
- **THEN** los DTOs devuelven `stockSemaphore` igual a `"RED"`, `"YELLOW"` y `"GREEN"` respectivamente

#### Scenario: Filtrado por stockSemaphore e imageStatus en el listado administrativo
- **WHEN** el administrador consulta `GET /api/v1/admin/products?stockSemaphore=YELLOW&imageStatus=PENDING_APPROVAL`
- **THEN** el sistema devuelve únicamente productos cuya disponibilidad cumple `0 < stock_available <= low_stock_threshold` y cuyo `image_status` es `"PENDING_APPROVAL"`

#### Scenario: Busqueda administrativa insensible a tildes
- **WHEN** existe un producto llamado `"Taza Cerámica Artesanal"` y el administrador consulta `GET /api/v1/admin/products?q=ceramica` (o `q=Cerámica`)
- **THEN** el sistema incluye el producto en los resultados independientemente de las tildes
