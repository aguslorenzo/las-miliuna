# Tasks

## 1. Navegación y Reset de Scroll (`/frontend`)

- [x] 1.1 Crear `frontend/src/components/ScrollToTop.jsx` y montarlo dentro de `<BrowserRouter>` en `frontend/src/App.jsx` para ejecutar `window.scrollTo(0, 0)` ante cambios de `pathname`, cambios de `categorySlug` o `q` en `/catalogo` (excluyendo `onlyInStock`, `merchantIds`, `sort` y `page`) y clics explícitos a la misma ruta (cambio de `location.key` con igual `pathname` y `search`); verificar con `npm run build` y prueba manual de navegación en rutas públicas y `/admin/**`.
- [x] 1.2 Actualizar los 4 enlaces de navegación en `frontend/src/components/Footer.jsx` (`Inicio`, `Catálogo`, `Emprendedores`, `Nosotras`) reemplazando `<a href="#...">` por `<Link to="...">` hacia `/`, `/catalogo`, `/emprendedores` y `/nosotras`, verificando que al hacer clic desde el pie de página (incluyendo re-clic en `Inicio` estando en `/`) la vista navega y se posiciona en `(0, 0)`.

## 2. Integridad y Refresco de Categorías (`/frontend` + `/backend`)

- [x] 2.1 En `frontend/src/pages/admin/AdminCatalog.jsx`, construir `categoriesById` memorizado para renderizar el nombre vivo de cada categoría en la tabla (`categoriesById.get(product.categoryId)?.name ?? product.categoryName`) y actualizar `onChanged` de `CategoriesModal` para ejecutar `loadMetadata()` y recargar `loadProducts()` cuando `dirtyCount === 0`, verificando que renombrar una categoría con filtro activo por `categoryId` (incluso regenerando el `slug`) o con filas `dirtyRows` actualiza la grilla sin perder ediciones ni dejar huérfano el filtro.
- [x] 2.2 Agregar un test de integración en `backend/src/test/java/com/miliuna/api/AdminMerchantAndCategoryIntegrationTest.java` que cree un producto asociado a una categoría, la renombre mediante `PATCH /api/v1/admin/categories/{id}` y verifique que `GET /api/v1/admin/products` (filtrado por `categoryId`) y `GET /api/v1/public/catalog/products` (filtrado por el nuevo `categorySlug`) devuelven inmediatamente el nuevo `categoryName` y `categorySlug`; ejecutar `./gradlew test --tests com.miliuna.api.AdminMerchantAndCategoryIntegrationTest`.

## 3. Unificación de Marca a `"Las Miliuna"` (`/frontend` + `/backend`)

- [x] 3.1 Actualizar `frontend/index.html` ajustando `<html lang="es-AR">` y confirmando que `<title>` y etiquetas `<meta>` no contengan variantes del nombre viejo; reemplazar `"Las Mili y Una"` por `"Las Miliuna"` en `frontend/src/components/admin/AdminLayout.jsx`, `frontend/src/pages/Login.jsx` (manteniendo el `placeholder` del email admin), `frontend/src/components/admin/OrderDetailDrawer.jsx`, `frontend/src/pages/admin/AdminPos.jsx` y `frontend/src/utils/dateAr.js`, verificando con búsqueda global en `frontend/src` y `frontend/index.html` que no queden variantes visibles antiguas y que `npm run build` compile sin errores.
- [x] 3.2 Actualizar `app.default-store-name` en `backend/src/main/resources/application.yaml`, el default y la sincronización condicional en `backend/src/main/java/com/miliuna/api/common/seed/DataSeeder.java` (actualizar `existingStore.name` a `defaultStoreName` únicamente cuando sea exactamente `"Las Mili y Una"`, preservando `slug` y nombres personalizados), el título de `backend/src/main/java/com/miliuna/api/common/config/OpenApiConfig.java` y las pruebas en `backend/src/test/java/com/miliuna/api/ApiApplicationTests.java` (incluyendo verificación de la actualización condicional de `"Las Mili y Una"` y preservación de nombre personalizado); ejecutar `./gradlew test --tests com.miliuna.api.ApiApplicationTests`.

## 4. Verificación Final de Integración

- [x] 4.1 Ejecutar la suite de build del frontend (`npm run build` en `/frontend`) y los tests afectados del backend (`./gradlew test` en `/backend`), verificando que no haya regresiones en contratos ni variantes residuales de `"Las Mili y Una"` en textos visibles.
