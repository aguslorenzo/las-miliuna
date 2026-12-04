# Proposal: Spec 1 — Catálogo, Inventario (Admin & Público), Motor de Ingesta CSV y `/auth/me`

## Why

Con el esquema fundacional, la autenticación JWT y el modo operativo listos en el Spec 0, el backend de **Las Mili y Una** necesita habilitar la operación diaria de inventario multi-emprendedor antes de poder procesar ventas web o en el POS físico: Milagros debe poder gestionar emprendedores con su prefijo único de SKU (`sku_prefix`), organizar categorías, administrar productos de forma individual o masiva en grilla, importar y exportar planillas CSV de cada emprendedor con tolerancia a las particularidades regionales de Excel en Argentina, exponer el catálogo público filtrable para el frontend en Vercel (respetando la aprobación manual de imágenes) y validar la sesión activa al recargar mediante `GET /api/v1/auth/me`.

## What Changes

- **Migración Flyway V2 (`V2__add_merchant_sku_prefix_and_product_threshold.sql`) y Evolución del Dominio JPA**:
  - En `store_merchants`: adición de `sku_prefix VARCHAR(20) NOT NULL` con restricción `UNIQUE (store_id, sku_prefix)` y `fee_due_day INTEGER` con `CHECK (fee_due_day BETWEEN 1 AND 31)`.
  - En `products`: adición de `low_stock_threshold INTEGER NOT NULL DEFAULT 2` con `CHECK (low_stock_threshold >= 0)` e índice compuesto `idx_products_store_public_created ON products (store_id, is_active, created_at DESC)`.
  - Actualización de las entidades `StoreMerchant` y `Product`, y extensión de `ProductRepository` con `JpaSpecificationExecutor<Product>`.
- **Validación de Sesión Activa (`GET /api/v1/auth/me`)**:
  - Nuevo endpoint autenticado en `AuthController` que verifica que el usuario del JWT siga activo en base de datos y retorna `{ userId, email, role, storeId, storeName, storeSlug, operationalMode }`.
- **Gestión Administrativa de Emprendedores, Categorías e Inventario (`/api/v1/admin/**`, `ROLE_ADMIN`)**:
  - CRUD de emprendedores por tienda (`Merchant` + `StoreMerchant`) gestionando `brandName` (`display_name`), `skuPrefix` (normalizado a `UPPERCASE` alfanumérico sin guiones finales y único por tienda), `contactPhone`, `monthlySpaceFee` (`monthly_rent_amount`), `feeDueDay` e `isActive`.
  - CRUD de categorías por tienda (`Category`) con generación/validación de `slug` único por `store_id`.
  - CRUD de productos e inventario (`Product`): alta manual (`POST`), edición parcial (`PATCH`), baja lógica (`is_active = false`), actualización en lote (`PATCH /api/v1/admin/products/batch` con control de concurrencia `@Version`) y listado paginado/filtrable (`merchantId`, búsqueda `q` por `sku`/`name`) con cálculo de semáforo de stock (`RED`, `YELLOW`, `GREEN`).
  - **Normalización Idempotente de SKU**: tanto en alta manual como en ingesta CSV, el código se normaliza a `trim().toUpperCase()` (reemplazando espacios internos por `-`) y garantiza el prefijo `{PREFIX}-` sin duplicarlo si ya está presente (ej. `C1` -> `T3-C1`, `T3-C1` -> `T3-C1`).
- **Motor de Importación y Exportación CSV (`/api/v1/admin/merchants/{merchantId}/catalog/csv`)**:
  - Incorporación de `org.apache.commons:commons-csv:1.12.0` en `backend/build.gradle.kts`.
  - Exportación (`GET`): descarga del catálogo del emprendedor en CSV UTF-8 con BOM compatible con Microsoft Excel (`Código, Detalle, Cantidad, Precio Unitario, Categoría`).
  - Importación (`POST` `multipart/form-data` con `overwriteMode` boolean default `false`): decodificación resiliente (remoción de UTF-8 BOM, UTF-8 estricto con fallback automático a `Windows-1252`), autodetección de delimitador (`;` vs `,`), parseo estricto de precios argentinos (`$ 12.500`, `12.500,50`, `12500,50`, `12500.50`, `12500`), resolución estricta case-insensitive de categoría opcional (sin autocreación), detección de SKUs duplicados en el archivo o colisiones con otros emprendedores, y ejecución transaccional **todo-o-nada** (`@Transactional`) devolviendo `HTTP 422 Unprocessable Entity` con `rowErrors` detallados ante cualquier fila inválida.
- **Catálogo Público para el Frontend (`/api/v1/public/catalog/**`)**:
  - Endpoints `GET` de libre navegación (sin `@RequireOnlineStoreOpen`): listado paginado de productos (`GET /api/v1/public/catalog/products`) con filtros combinables (`merchantIds`, `categoryId`, `categorySlug`, `q`, `onlyInStock` default `false`, ordenamiento por `unitPrice` y `createdAt`), detalle de producto (`GET /api/v1/public/catalog/products/{id}`), listado de categorías activas (`GET /api/v1/public/catalog/categories`) y listado de emprendedores activos (`GET /api/v1/public/catalog/merchants`).
  - Visibilidad por defecto de productos agotados con `inStock: false` y `stockAvailable: 0`.
  - Regla de privacidad/aprobación de fotos: `imageUrl` solo se expone en respuestas públicas cuando `image_status == APPROVED`; en caso contrario se devuelve `null`.

## Capabilities

### New Capabilities
- `admin-merchant-and-category-management`: Gestión administrativa (`ROLE_ADMIN`) de emprendedores vinculados a la tienda (`sku_prefix` único por tienda, `brand_name`, canon mensual, día de vencimiento, estado activo) y categorías de catálogo con `slug` único por tienda.
- `admin-product-inventory-management`: Gestión administrativa de productos e inventario con normalización idempotente de SKU (`{PREFIX}-{CODE}`), alta manual, edición individual, baja lógica, actualización masiva en grilla (`batch`) con optimistic locking (`@Version`), listado paginado/filtrable y cálculo de semáforo de stock (`RED`, `YELLOW`, `GREEN`).
- `merchant-catalog-csv-engine`: Motor de exportación CSV (UTF-8 con BOM) e importación CSV transaccional todo-o-nada por emprendedor con resiliencia regional argentina (UTF-8 / Windows-1252, delimitador `;` o `,`, formatos monetarios con punto de miles y coma decimal), validación exhaustiva por fila (`HTTP 422` con `rowErrors`) y modos de suma (`overwriteMode=false`) o sobreescritura de stock disponible (`overwriteMode=true`).
- `public-catalog-browsing`: Consulta pública del catálogo de la tienda (productos paginados con filtros multi-emprendedor, categoría, búsqueda, disponibilidad y ordenamiento; detalle de producto; categorías y emprendedores activos), navegable independientemente del modo operativo del local físico y con ocultamiento de `imageUrl` hasta que `image_status` sea `APPROVED`.

### Modified Capabilities
- `core-database-schema`: Incorporación de la migración `V2__add_merchant_sku_prefix_and_product_threshold.sql` que extiende `store_merchants` (`sku_prefix`, `fee_due_day`, `UNIQUE(store_id, sku_prefix)`), extiende `products` (`low_stock_threshold`, índice `idx_products_store_public_created`) y actualiza las entidades JPA correspondientes.
- `auth-and-tenant-context`: Incorporación del endpoint autenticado `GET /api/v1/auth/me` para validar la vigencia de la sesión del usuario activo y retornar el contexto completo de usuario y tienda (`operationalMode`, `storeSlug`, `storeName`).

## Impact

- **Base de Datos y Migraciones**:
  - Nuevo archivo `backend/src/main/resources/db/migration/V2__add_merchant_sku_prefix_and_product_threshold.sql`.
- **Dependencias (`backend/build.gradle.kts`)**:
  - Adición de `org.apache.commons:commons-csv:1.12.0`.
- **Código Backend (`com.miliuna.api`)**:
  - `auth`: nuevo DTO `CurrentUserResponse` y endpoint `GET /api/v1/auth/me` en `AuthController` / `AuthService`.
  - `merchant`: actualización de `StoreMerchant` y `StoreMerchantRepository`; nuevos paquetes `merchant/api` (controlador admin y DTOs) y `merchant/service`.
  - `catalog`: actualización de `Product`, `ProductRepository` (`JpaSpecificationExecutor`) y `CategoryRepository`; nuevos controladores, servicios, especificaciones JPA, parser/exportador CSV y DTOs en `catalog/api`, `catalog/service` y `catalog/csv`.
  - `common/exception`: soporte en `GlobalExceptionHandler` para errores de validación de lotes CSV (`HTTP 422 Unprocessable Entity` con propiedad `rowErrors` en `ProblemDetail`).
- **Testing**:
  - Tests unitarios dedicados para el parser de CSV y normalizador de precios/SKUs.
  - Tests de integración con Testcontainers (`postgres:16-alpine`) para migración V2, `/auth/me`, CRUDs administrativos, batch update, motor CSV y catálogo público.
