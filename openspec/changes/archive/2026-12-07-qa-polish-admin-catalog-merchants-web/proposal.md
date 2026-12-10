# Proposal

## Why

Tras las pruebas de QA de la tienda pública aparecieron fricciones concretas (búsquedas sensibles a tildes, tarjetas flip que bloquean la navegación en ciertos navegadores, aviso de modo vidriera poco visible al scrollear y estimador de envío sin CP visible). Al mismo tiempo, las rutas administrativas `/admin/catalogo` y `/admin/emprendedores` siguen siendo placeholders y bloquean la operación diaria de inventario, carga/descarga CSV, categorías y gestión de marcas/perfiles públicos.

## What Changes

- **Backend (`/backend`) — Micro-ajustes acotados:**
  - Migración Flyway `V7__enable_unaccent_extension.sql` habilitando la extensión `unaccent` en PostgreSQL 16.
  - Búsqueda de texto `q` insensible a tildes en `ProductSpecifications` (`forAdminFilter`, `forPublicCatalog`, `forPosSearch`).
  - Nuevos query params opcionales `stockSemaphore` (`RED` | `YELLOW` | `GREEN`) e `imageStatus` (`NONE` | `PENDING_APPROVAL` | `APPROVED`) en `GET /api/v1/admin/products`.
  - Tests de integración con Testcontainers (`postgres:16-alpine`) cubriendo búsqueda sin tildes y filtros nuevos.
- **Frontend — Pulido de QA Tienda Pública (`/frontend`):**
  - `Entrepreneurs.jsx`: alternar `pointer-events-none` en la cara inactiva del flip manteniendo `e.stopPropagation()` en "Ver productos".
  - `StoreStatusBanner.jsx`: banner `sticky top-0 z-40` con copy explícito de "modo vidriera".
  - `CartDrawer.jsx`: copy reforzado de "modo vidriera" arriba del botón deshabilitado y `refreshStatus()` al abrir el drawer.
  - `CheckoutModal.jsx`: destacar zona + CP en el estimador de envío (*"Estimado para {zona} (CP {cp}): $X — se coordina aparte con Mili"*).
- **Frontend — Cliente API (`/frontend/src/api/`):**
  - Extender `client.js` para `FormData` (multipart sin forzar `Content-Type`), descarga binaria (`Blob`) con `Bearer` token y exposición de `rowErrors` en `ApiError`.
  - Ampliar `adminApi.js` con endpoints de productos, batch, categorías, CSV por emprendedor y emprendedores.
- **Frontend — Admin Catálogo Editable, Categorías y CSV (`/admin/catalogo`):**
  - Reemplazar placeholder por grilla editable con estado `dirtyRows` conectado a `PATCH /api/v1/admin/products/batch`, manejo de `409 CONCURRENCY_CONFLICT`, alta y edición completa de producto, aprobación rápida de foto, modal/drawer de categorías, descarga CSV (directa si hay emprendedor filtrado o mini-modal selector si está en "Todos") y carga CSV con `overwriteMode` y tabla de `rowErrors`.
- **Frontend — Admin Emprendedores (`/admin/emprendedores`):**
  - Reemplazar placeholder por listado filtrable y modal de alta/edición cubriendo datos comerciales/internos y perfil público (`publicBio`, `coverImageUrl` con preview, `location`, `instagramHandle`).

**Fuera de alcance:** Caja POS (`/admin/pos`), Órdenes (`/admin/ordenes`), Cuenta Corriente (`/admin/cuenta-corriente`), Zonas de Envío (`/admin/envios`) y subida directa de archivos de imagen a object storage (se mantiene gestión por `imageUrl`).

## Capabilities

### New Capabilities
- `admin-catalog-csv-categories-web`: Pantalla administrativa `/admin/catalogo` con grilla editable en lote (`dirtyRows` + concurrencia optimista), filtros avanzados paginados, alta/edición individual, aprobación rápida de fotos, gestión de categorías y carga/descarga CSV por emprendedor.
- `admin-merchants-web`: Pantalla administrativa `/admin/emprendedores` con listado filtrable y alta/edición de emprendedores abarcando condiciones comerciales internas y perfil público de tienda.

### Modified Capabilities
- `admin-product-inventory-management`: Agregar filtros opcionales `stockSemaphore` e `imageStatus` en `GET /api/v1/admin/products` y búsqueda `q` insensible a tildes (`unaccent`).
- `public-catalog-browsing`: Hacer la búsqueda `q` del catálogo público insensible a tildes mediante `unaccent`.
- `public-storefront-web`: Pulido QA de `StoreStatusBanner` sticky en modo vidriera, navegación fiable en tarjetas flip de `Entrepreneurs` y extensión del cliente API para `FormData`/`Blob`/`rowErrors`.
- `public-cart-checkout-and-return-web`: Refresco de estado operativo al abrir `CartDrawer` con copy de modo vidriera, y visualización destacada de zona + código postal en el estimador de `CheckoutModal`.

## Impact

- **Backend:** `V7__enable_unaccent_extension.sql`, `ProductSpecifications.java`, `AdminProductController.java`, `AdminProductService.java` y tests de integración en `backend/src/test`.
- **Frontend:** `api/client.js`, `api/adminApi.js`, `App.jsx`, `pages/Entrepreneurs.jsx`, `components/StoreStatusBanner.jsx`, `components/CartDrawer.jsx`, `components/CheckoutModal.jsx`, y nuevas páginas/componentes bajo `pages/admin/` y `components/admin/`.
- **Dependencias:** Ninguna dependencia nueva requerida (usa PostgreSQL `unaccent` estándar y stack React/Tailwind/`lucide-react` existente).
