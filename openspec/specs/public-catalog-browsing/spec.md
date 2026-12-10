# public-catalog-browsing Specification

## Purpose
Define los endpoints públicos de lectura del catálogo de la tienda (`/api/v1/public/catalog/**`) para el frontend web, incluyendo paginación, filtros multi-emprendedor, categoría, búsqueda de texto, visibilidad de productos sin stock, navegación libre durante pausas del checkout y protección de privacidad/aprobación de imágenes (`image_status == APPROVED`).

## Requirements

### Requirement: Public Catalog Product Listing and Detail with Multi-Filter Support
El sistema MUST exponer `GET /api/v1/public/catalog/products` y `GET /api/v1/public/catalog/products/{id}` resueltos por `StoreContextResolver` y **sin** `@RequireOnlineStoreOpen`, retornando solo productos activos (`channel_visibility IN ('BOTH', 'WEB_ONLY')`) de emprendedores activos, con soporte de paginación, `merchantIds`, `categoryId`, `categorySlug`, `q` (búsqueda insensible a mayúsculas y tildes), `onlyInStock` (default `false`) y ordenamiento (`unitPrice,asc|desc` y `createdAt,desc`).

#### Scenario: Navegacion normal del catalogo publico cuando el local fisico esta abierto (POS_OPEN_WEB_PAUSED)
- **WHEN** la tienda se encuentra en modo `POS_OPEN_WEB_PAUSED` y un cliente consulta `GET /api/v1/public/catalog/products` o `GET /api/v1/public/catalog/products/{id}`
- **THEN** el sistema responde `HTTP 200 OK` con los productos del catálogo sin bloquear la lectura con `423 Locked`

#### Scenario: Productos sin stock visibles por defecto con inStock false y filtrables con onlyInStock
- **WHEN** un cliente consulta `GET /api/v1/public/catalog/products` sin enviar `onlyInStock` (o con `onlyInStock=false`) y existe un producto activo con `stock_available = 0`
- **THEN** el producto aparece en los resultados con `stockAvailable = 0` e `inStock = false`, y desaparece de los resultados cuando se consulta con `onlyInStock=true`

#### Scenario: Filtrado combinado por multiples emprendedores, slug de categoria y busqueda de texto
- **WHEN** un cliente consulta `GET /api/v1/public/catalog/products?merchantIds={id1},{id2}&categorySlug=ceramica&q=taza`
- **THEN** el sistema devuelve únicamente los productos activos con visibilidad `BOTH` o `WEB_ONLY` que pertenecen a `{id1}` o `{id2}`, a la categoría con slug `"ceramica"` y cuyo nombre o SKU contiene `"taza"`

#### Scenario: Busqueda publica insensible a tildes
- **WHEN** existe un producto activo llamado `"Taza Cerámica Artesanal"` y un visitante consulta `GET /api/v1/public/catalog/products?q=ceramica` (o viceversa con `q=Cerámica` buscando `"ceramica"`)
- **THEN** el sistema devuelve el producto coincidente sin requerir coincidencia exacta de diacríticos

### Requirement: Strict Image Approval Gating in Public Catalog Responses
En todos los endpoints públicos de catálogo (`GET /api/v1/public/catalog/products` y `GET /api/v1/public/catalog/products/{id}`), el sistema MUST exponer el valor de `imageUrl` **únicamente** cuando `product.imageStatus == ImageStatus.APPROVED`.
- Si `imageStatus` es `NONE` o `PENDING_APPROVAL`, el DTO público MUST devolver `imageUrl: null` aunque la columna `image_url` en la base de datos contenga una URL cargada.

#### Scenario: Ocultamiento de imageUrl en catalogo publico cuando la imagen esta pendiente de aprobacion
- **WHEN** un producto activo tiene `image_url = "https://cdn.example.com/foto.jpg"` e `image_status = "PENDING_APPROVAL"` y un cliente consulta `GET /api/v1/public/catalog/products` o `GET /api/v1/public/catalog/products/{id}`
- **THEN** la respuesta pública devuelve `imageUrl = null` para ese producto, y solo devuelve `"https://cdn.example.com/foto.jpg"` después de que un administrador cambia su `image_status` a `"APPROVED"`

### Requirement: Lightweight Public Categories and Merchants Endpoints
El sistema MUST exponer:
- `GET /api/v1/public/catalog/categories`: devuelve la lista de categorías activas (`is_active = true`) de la tienda ordenadas alfabéticamente por `name` (`id`, `name`, `slug`).
- `GET /api/v1/public/catalog/merchants`: devuelve la lista de emprendedores activos en la tienda (`store_merchants.is_active = true`) ordenados alfabéticamente por `brandName`, incluyendo `merchantId`, `brandName`, `skuPrefix`, `publicBio`, `coverImageUrl`, `location` e `instagramHandle` (admitiendo `null` cuando no estén cargados, y sin exponer notas internas ni datos de contacto privados).

#### Scenario: Listado publico de categorias y emprendedores activos para filtros del frontend
- **WHEN** el frontend consulta `GET /api/v1/public/catalog/categories` y `GET /api/v1/public/catalog/merchants`
- **THEN** el sistema responde `HTTP 200 OK` en ambos endpoints devolviendo únicamente las categorías y los emprendedores con `is_active = true` en la tienda resuelta

#### Scenario: Exposicion de campos de perfil publico de emprendedores sin filtrar datos privados
- **WHEN** un emprendedor activo tiene cargados `public_bio`, `cover_image_url`, `location`, `instagram_handle` y `notes` internas, y un cliente consulta `GET /api/v1/public/catalog/merchants`
- **THEN** el sistema devuelve `publicBio`, `coverImageUrl`, `location` e `instagramHandle` con sus valores correspondientes y omite `notes`, `contactPhone` y `contactEmail` de la respuesta pública
