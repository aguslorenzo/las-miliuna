# admin-merchant-and-category-management Specification

## Purpose
Define la gestión administrativa (`ROLE_ADMIN`) de emprendedores vinculados a la tienda (`Merchant` + `StoreMerchant` con `sku_prefix` normalizado y único por tienda) y de categorías de productos (`Category` con `slug` único por tienda) bajo `/api/v1/admin/**`.

## Requirements

### Requirement: Store-Scoped Admin Merchant CRUD and SKU Prefix Normalization
El sistema MUST proveer endpoints bajo `/api/v1/admin/merchants` (`ROLE_ADMIN`) aislados por el `store_id` del JWT para crear, listar, consultar y editar emprendedores (`brandName`, `skuPrefix`, `contactPhone`, `monthlySpaceFee`, `feeDueDay`, `isActive`). El `skuPrefix` MUST normalizarse a `UPPERCASE` alfanumérico (`1..20` caracteres, sin guiones finales) y ser único por tienda (`HTTP 409 Conflict` si colisiona).

#### Scenario: Alta exitosa de emprendedor con normalizacion de skuPrefix
- **WHEN** un administrador envía `POST /api/v1/admin/merchants` con `brandName = "Taller 3"`, `skuPrefix = " t3- "`, `contactPhone = "1122334455"`, `monthlySpaceFee = 45000.00` y `feeDueDay = 10`
- **THEN** el sistema crea el `Merchant` y su vínculo `StoreMerchant` para la tienda del admin con `skuPrefix = "T3"`, `isActive = true` y responde `HTTP 201 Created`

#### Scenario: Rechazo por skuPrefix duplicado en la misma tienda
- **WHEN** un administrador intenta crear o actualizar un emprendedor con un `skuPrefix` que, una vez normalizado, ya pertenece a otro emprendedor en la misma tienda
- **THEN** el sistema responde `HTTP 409 Conflict` con `ProblemDetail` en español indicando que el prefijo de SKU ya está en uso

#### Scenario: Edicion y baja logica de emprendedor en la tienda
- **WHEN** un administrador envía `PATCH /api/v1/admin/merchants/{merchantId}` actualizando `monthlySpaceFee`, `feeDueDay` o `isActive = false`
- **THEN** el sistema actualiza los datos del emprendedor en la tienda del admin y responde `HTTP 200 OK`

### Requirement: Store-Scoped Admin Category CRUD with Unique Slug
El sistema MUST proveer endpoints bajo `/api/v1/admin/categories` (`ROLE_ADMIN`) para crear, listar, editar y desactivar categorías en la tienda del administrador. El sistema MUST generar o normalizar el `slug` en minúsculas sin tildes separado por guiones (`-`) y rechazar duplicados dentro del mismo `store_id` con `HTTP 409 Conflict` y `ProblemDetail` en español. Al renombrar una categoría, los productos asociados mediante `category_id` MUST reflejar inmediatamente el nuevo nombre (y slug) tanto en los listados administrativos como en los públicos, sin depender de copias en texto plano.

#### Scenario: Creacion de categoria con generacion automatica de slug sin tildes
- **WHEN** un administrador envía `POST /api/v1/admin/categories` con `{ "name": "Velas & Aromas Cerámica" }`
- **THEN** el sistema genera `slug = "velas-aromas-ceramica"` para la tienda del admin, persiste la categoría activa y responde `HTTP 201 Created`

#### Scenario: Rechazo por categoria con slug duplicado en la misma tienda
- **WHEN** un administrador intenta crear o renombrar una categoría cuyo `slug` normalizado colisiona con otra categoría de la misma tienda
- **THEN** el sistema responde `HTTP 409 Conflict` con `ProblemDetail` en español

#### Scenario: Renombre de categoria se propaga inmediatamente a productos en admin y tienda publica
- **WHEN** un administrador renombra una categoría existente vía `PATCH /api/v1/admin/categories/{categoryId}` que ya tiene productos asociados por `category_id`
- **THEN** las consultas posteriores a `GET /api/v1/admin/products` y `GET /api/v1/public/catalog/products` devuelven el nuevo `categoryName` (y el nuevo `categorySlug` en catálogo público) para esos productos, y el filtrado por `categoryId` y por el nuevo `categorySlug` continúa encontrando los productos asociados
