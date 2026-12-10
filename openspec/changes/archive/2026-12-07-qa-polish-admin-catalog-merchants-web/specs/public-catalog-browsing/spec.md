# Spec Delta

## MODIFIED Requirements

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
