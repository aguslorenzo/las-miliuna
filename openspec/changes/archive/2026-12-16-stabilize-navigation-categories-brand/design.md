# Design

## Context

Ver `proposal.md` para la motivación y alcance. Técnicamente, la aplicación frontend usa `react-router-dom` con `<BrowserRouter>` y ambos layouts (`PublicLayout` y `AdminLayout`) scrollean sobre `window`. En base de datos (`V1__init_core_schema.sql`), `products.category_id` es una FK pura hacia `categories(id)` y todos los servicios del backend resuelven el nombre de categoría en lectura. En `/admin/catalogo`, el filtro por categoría opera por `categoryId` (UUID), mientras que la tabla renderiza `product.categoryName` del último fetch de productos. Por último, `DataSeeder` corre al arranque del backend y actualmente solo crea `stores` si no existe el `default-store-slug`.

## Goals / Non-Goals

**Goals:**
- Garantizar un reset de scroll predecible en toda la SPA sin introducir saltos molestos durante filtrado secundario en `/catalogo`.
- Asegurar consistencia visual inmediata al renombrar categorías en `/admin/catalogo`, protegiendo ediciones inline pendientes (`dirtyRows`) y el filtro activo por `categoryId`.
- Sincronizar el nombre visible de marca a `"Las Miliuna"` tanto en instalaciones limpias como en entornos staging/demo ya desplegados sin crear migraciones SQL invasivas ni alterar contratos.

**Non-Goals:**
- No introducir una librería de caché global (React Query / Redux) ni cambiar el enrutamiento de `/catalogo` de `categorySlug` a `categoryId`.
- No modificar migraciones Flyway existentes ni alterar identificadores técnicos (`las-mili-y-una`, `admin@lasmiliyuna.com`, `com.miliuna.api`, claves de storage).
- No rediseñar la sección de "Ayuda" del `Footer` (enlaces aún sin páginas dedicadas).

## Decisions

### 1. Disparador selectivo de `ScrollToTop` con `useRef`
- **Decisión:** Implementar `src/components/ScrollToTop.jsx` montado dentro de `<BrowserRouter>` en `App.jsx`, observando `location` (`pathname`, `search`, `key`) mediante `useRef` del estado previo:
  - Si cambia `pathname` → `window.scrollTo(0, 0)`.
  - Si `pathname === "/catalogo"` y cambia `categorySlug` o `q` (extraídos con `URLSearchParams`) → `window.scrollTo(0, 0)`.
  - Si `pathname` y `search` son idénticos al estado previo, pero cambió `location.key` (clic explícito en un `<Link>` hacia la misma ruta, por ejemplo "Inicio" en el `Footer` estando al final de `/`) → `window.scrollTo(0, 0)`.
  - Si solo cambian `onlyInStock`, `merchantIds`, `sort` o `page` (este último ya manejado con `smooth` en `Catalog.jsx`) → no disparar scroll forzado.
- **Alternativa considerada:** Escuchar únicamente `pathname` o `pathname + search`. Solo `pathname` no cubriría búsquedas desde el `Navbar` ni clics repetidos en "Inicio"; `pathname + search` haría saltar la pantalla al tildar checkboxes en `FilterDropdown`.

### 2. Refresco no destructivo de categorías en `AdminCatalog.jsx`
- **Decisión:**
  - Construir un `categoriesById` memorizado (`useMemo`) a partir del estado `categories`.
  - En la celda de categoría de la tabla, renderizar `categoriesById.get(product.categoryId)?.name ?? product.categoryName` para que cualquier renombre en `CategoriesModal` se refleje en el acto incluso si existen `dirtyRows`.
  - Cambiar el callback `onChanged` de `CategoriesModal` a un handler `handleCategoriesChanged` que ejecute `await loadMetadata()` y, si `Object.keys(dirtyRows).length === 0`, también ejecute `loadProducts()`.
  - El filtro `categoryFilter` almacena `categoryId` (UUID), por lo que regenerar `slug` al renombrar nunca deja el filtro huérfano; igualmente se valida explícitamente en pruebas.
- **Alternativa considerada:** Llamar siempre a `loadProducts()` al cerrar `CategoriesModal`. Descartado porque sobrescribiría o desincronizaría ediciones inline sin guardar.

### 3. Sincronización condicional del nombre de tienda en `DataSeeder.java`
- **Decisión:** Cambiar el default de `app.default-store-name` en `application.yaml` y `DataSeeder.java` a `"Las Miliuna"`. En el `.map(existingStore -> ...)` de `DataSeeder.seedInitialData()`, si `"Las Mili y Una".equals(existingStore.getName())` y no coincide con `defaultStoreName`, actualizar `existingStore.setName(defaultStoreName)` y guardar junto con el chequeo existente de `whatsappPhone`.
- **Alternativa considerada:** Crear una nueva migración Flyway `V8__...` con `UPDATE stores SET name = 'Las Miliuna'`. Descartado porque el nombre de la tienda es dato configurable vía `APP_DEFAULT_STORE_NAME` y `DataSeeder` ya es el responsable de inicializar la tienda default sin acoplar datos demo al esquema SQL.

## Risks / Trade-offs

- **[Riesgo] En `Catalog.jsx`, el usuario podría estar en `/catalogo?categorySlug=slug-viejo` en otra pestaña justo cuando un admin renombra la categoría y cambia el `slug`.** → Mitigación: Comportamiento esperado por contrato de URL basada en `slug`; al volver a `Home` o recargar el catálogo se muestran las categorías actualizadas desde `/api/v1/public/catalog/categories` sin caché local.
- **[Riesgo] En `DataSeeder.java`, si un entorno productivo renombró la tienda a otro nombre comercial, no debe sobrescribirse.** → Mitigación: La condición compara exactamente `"Las Mili y Una".equals(existingStore.getName())`, dejando intacto cualquier otro nombre personalizado y manteniendo `slug` inalterado.
- **[Riesgo] `Footer.jsx` requiere estar siempre renderizado dentro de `<BrowserRouter>` al usar `<Link>`.** → Mitigación: Todas las páginas públicas que renderizan `<Footer />` viven bajo `<BrowserRouter>` en `App.jsx`.
