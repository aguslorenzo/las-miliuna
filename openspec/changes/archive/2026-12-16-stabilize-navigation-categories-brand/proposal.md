# Proposal

## Why

Antes de sumar nuevas reglas de negocio, existen tres deudas técnicas visibles en la experiencia de usuario y la consistencia del catálogo: al navegar entre vistas o desde el pie de página el scroll no se reinicia (y los enlaces del `Footer` apuntan a anclas inexistentes), al renombrar una categoría desde `/admin/catalogo` la grilla de productos mantiene temporalmente el nombre anterior hasta recargar, y persisten textos visibles con la variante antigua `"Las Mili y Una"` en el panel administrativo, mensajes de WhatsApp y configuración por defecto del backend.

## What Changes

- **Reset de scroll y navegación consistente (`/frontend`):**
  - Incorporar un componente `ScrollToTop` dentro de `<BrowserRouter>` en `App.jsx` que ejecute `window.scrollTo(0, 0)` ante cambios de `pathname`, cambios de `categorySlug` o `q` en `/catalogo` (sin disparar al cambiar `onlyInStock`, `merchantIds` o `sort`), y clics explícitos a la misma ruta (detectados por cambio de `location.key` manteniendo `pathname` y `search`).
  - Reemplazar los enlaces `<a href="#...">` de navegación en `Footer.jsx` por `<Link to="...">` de `react-router-dom` apuntando a `/`, `/catalogo`, `/emprendedores` y `/nosotras`.
- **Integridad y refresco al renombrar categorías (`/frontend` + test `/backend`):**
  - En `AdminCatalog.jsx`, resolver el nombre de categoría mostrado en la grilla desde el mapa vivo de categorías (`categoriesById`, con fallback a `product.categoryName`) y refrescar `loadProducts()` tras cambios en `CategoriesModal` cuando no existan ediciones inline pendientes (`dirtyCount === 0`), manteniendo intacto el filtro activo por `categoryId` (UUID) aunque cambie el `slug`.
  - Incorporar un test de integración en `AdminMerchantAndCategoryIntegrationTest.java` que verifique que renombrar una categoría vía `PATCH /api/v1/admin/categories/{id}` refleja inmediatamente el nuevo nombre y slug en los listados de productos admin y público sin duplicar nombres en texto plano.
- **Unificación global de marca a `"Las Miliuna"` (`/frontend` + `/backend`):**
  - Unificar todas las variantes visibles `"Las Mili y Una"` a `"Las Miliuna"` en `AdminLayout.jsx`, `Login.jsx`, `OrderDetailDrawer.jsx`, `AdminPos.jsx` y `dateAr.js`, y ajustar `<html lang="es-AR">` en `frontend/index.html` (verificando que no haya `<meta>` con el nombre antiguo).
  - Actualizar `app.default-store-name` en `application.yaml`, el default de `DataSeeder.java` y el título de `OpenApiConfig.java` a `"Las Miliuna"`, agregando en `DataSeeder.java` la actualización condicional de `existingStore.name` a `defaultStoreName` únicamente cuando su valor actual sea exactamente `"Las Mili y Una"` (sin tocar el `slug` ni otros nombres personalizados).
  - Actualizar la aserción correspondiente en `ApiApplicationTests.java`.
- **Sin cambios disruptivos (fuera de alcance):** No se modifican slugs técnicos (`las-mili-y-una`), credenciales demo (`admin@lasmiliyuna.com` ni el `placeholder` de `Login.jsx`), packages (`com.miliuna.api`), claves de `localStorage`, carpetas de Cloudinary, migraciones Flyway ya aplicadas ni referencias personales a `"Mili"` en mensajes de WhatsApp.

## Capabilities

### New Capabilities
<!-- Ninguna capacidad nueva: el cambio estabiliza y refuerza capacidades ya existentes. -->

### Modified Capabilities
- `public-storefront-web`: Agregar comportamiento de reset automático de scroll en navegación (cambios de ruta, `categorySlug`/`q` en `/catalogo` y re-clic en la misma ruta) y enlaces funcionales de React Router en el `Footer`, además de `lang="es-AR"` e identidad `"Las Miliuna"`.
- `admin-catalog-csv-categories-web`: Exigir que renombrar una categoría desde `CategoriesModal` actualice inmediatamente la columna de categoría de la grilla de productos sin perder ediciones inline pendientes ni dejar huérfano el filtro activo por `categoryId`.
- `admin-merchant-and-category-management`: Explicitar la propagación inmediata del renombre de categoría (nombre y slug) en productos asociados vía FK `category_id` tanto en endpoints administrativos como públicos.
- `admin-auth-and-shell-web`: Unificar la identidad visual y textual del shell administrativo, `/login`, plantillas operativas de WhatsApp y el nombre por defecto de la tienda en `DataSeeder` a `"Las Miliuna"` (con migración condicional desde `"Las Mili y Una"`).

## Impact

- **Frontend (`/frontend`):** `index.html`, `src/App.jsx`, nuevo `src/components/ScrollToTop.jsx`, `src/components/Footer.jsx`, `src/pages/admin/AdminCatalog.jsx`, `src/components/admin/AdminLayout.jsx`, `src/components/admin/OrderDetailDrawer.jsx`, `src/pages/Login.jsx`, `src/pages/admin/AdminPos.jsx`, `src/utils/dateAr.js`.
- **Backend (`/backend`):** `src/main/resources/application.yaml`, `src/main/java/com/miliuna/api/common/seed/DataSeeder.java`, `src/main/java/com/miliuna/api/common/config/OpenApiConfig.java`, `src/test/java/com/miliuna/api/ApiApplicationTests.java`, `src/test/java/com/miliuna/api/AdminMerchantAndCategoryIntegrationTest.java`.
- **Base de datos y contratos:** Sin nuevas migraciones Flyway, sin cambios en contratos REST ni en datos demo existentes.
