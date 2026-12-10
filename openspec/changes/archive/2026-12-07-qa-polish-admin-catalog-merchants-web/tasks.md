# Tasks

## 1. Backend: Búsqueda sin tildes (`unaccent`) y filtros de inventario Admin

- [x] 1.1 Crear migración Flyway `backend/src/main/resources/db/migration/V7__enable_unaccent_extension.sql` con `CREATE EXTENSION IF NOT EXISTS unaccent;` y verificar que Flyway aplica la migración sin errores al correr los tests.
- [x] 1.2 Actualizar `ProductSpecifications` (`forAdminFilter`, `forPublicCatalog`, `forPosSearch`) para normalizar `q` en Java (sin diacríticos y minúsculas) y comparar contra `cb.lower(cb.function("unaccent", String.class, root.get("name")))` y `sku`; agregar también predicados opcionales `stockSemaphore` (`RED`/`YELLOW`/`GREEN`) e `imageStatus` (`NONE`/`PENDING_APPROVAL`/`APPROVED`) en `forAdminFilter`.
- [x] 1.3 Exponer los query params opcionales `stockSemaphore` e `imageStatus` en `AdminProductController.listProducts` y propagarlos por `AdminProductService.listProducts`.
- [x] 1.4 Ampliar los tests de integración con Testcontainers (`postgres:16-alpine`) verificando búsqueda sin tildes (`ceramica` encuentra `Cerámica` y viceversa) en catálogo público y admin, y el filtrado por `stockSemaphore` e `imageStatus` en `GET /api/v1/admin/products`; verificar ejecución en verde con `./gradlew test`.

## 2. Frontend: Pulido de QA en Tienda Pública

- [x] 2.1 En `frontend/src/pages/Entrepreneurs.jsx`, alternar `pointer-events-none` en la cara inactiva de cada tarjeta flip (frente cuando `isFlipped`, dorso cuando `!isFlipped`) manteniendo `e.stopPropagation()` en el `<Link>` de "Ver productos"; verificar que el enlace navega a `/catalogo?merchantIds=...` sin revertir el giro.
- [x] 2.2 En `frontend/src/components/StoreStatusBanner.jsx`, aplicar posicionamiento `sticky top-0 z-40` y reforzar el copy explícito de "modo vidriera" cuando `operationalMode === 'POS_OPEN_WEB_PAUSED'`; verificar que permanece visible al scrollear y debajo de drawers/modales (`z-50`).
- [x] 2.3 En `frontend/src/components/CartDrawer.jsx`, llamar a `refreshStatus()` al abrir el drawer y reforzar el copy de "modo vidriera" arriba del botón deshabilitado "Finalizar Compra"; verificar que bloquea la apertura del checkout cuando la web está pausada.
- [x] 2.4 En `frontend/src/components/CheckoutModal.jsx`, destacar el nombre de la zona junto al código postal ingresado en el resultado de `/public/shipping/estimate` (ej. *"Estimado para Tandil (CP 7000): $X — se coordina aparte con Mili"*) tanto en el paso 1 como en el resumen lateral; verificar que `npm run lint` pasa sin warnings ni errores.

## 3. Frontend: Extensión del Cliente API (`client.js` y `adminApi.js`)

- [x] 3.1 Extender `frontend/src/api/client.js` para soportar envío de `FormData` sin forzar `Content-Type`, agregar `apiFetchBlob` para descargas binarias autenticadas con `Bearer` token y exponer `rowErrors` en `ApiError` ante respuestas RFC 7807 `422`; verificar sintaxis y lint.
- [x] 3.2 Ampliar `frontend/src/api/adminApi.js` con funciones para productos (`listAdminProducts`, `createAdminProduct`, `updateAdminProduct`, `batchUpdateAdminProducts`, `deactivateAdminProduct`), categorías (`listAdminCategories`, `createAdminCategory`, `updateAdminCategory`, `deactivateAdminCategory`), CSV (`exportMerchantCatalogCsv`, `importMerchantCatalogCsv`) y emprendedores (`listAdminMerchants`, `createAdminMerchant`, `updateAdminMerchant`); verificar que todos los campos coinciden con los DTOs backend.

## 4. Frontend: Admin Catálogo Editable, Categorías y CSV (`/admin/catalogo`)

- [x] 4.1 Crear `frontend/src/components/admin/ProductFormModal.jsx` para alta individual (`POST /api/v1/admin/products`) y edición completa (`PATCH /api/v1/admin/products/{id}`), incluyendo `merchantId`, `categoryId`, `sku`, `name`, `description`, `unitPrice`, `stockAvailable`, `lowStockThreshold`, `channelVisibility`, `imageUrl` (con preview), `imageStatus` e `isActive`, con validación de errores RFC 7807.
- [x] 4.2 Crear `frontend/src/components/admin/CategoriesModal.jsx` conectado a `/api/v1/admin/categories` para listar, crear, editar y desactivar lógicamente categorías, notificando al catálogo para refrescar los selectores.
- [x] 4.3 Crear `frontend/src/components/admin/CsvExportModal.jsx` (mini-modal selector de emprendedor cuando el filtro está en "Todos") y `frontend/src/components/admin/CsvImportModal.jsx` (selector de emprendedor destino, input `.csv`, toggle/radio `overwriteMode` *"Reposición"* vs *"Sobreescritura"*, guía de columnas, resumen `createdCount`/`updatedCount` y tabla detallada de `rowErrors` ante `422`).
- [x] 4.4 Crear `frontend/src/pages/admin/AdminCatalog.jsx` con barra de acciones ("Guardar cambios" con contador, "Descartar cambios", "+ Agregar Producto", "Descargar Catálogo (CSV)", "Cargar Catálogo (CSV)", "Gestionar Categorías"), barra de filtros (`q`, emprendedor, categoría, `stockSemaphore`, `imageStatus`, `isActive`) con paginación, grilla editable con `dirtyRows` (enviando solo `{ id, version, ...camposModificados }` a `PATCH /batch`), aprobación rápida de foto, confirmación al cambiar página/filtro con cambios sin guardar y manejo de `409 CONCURRENCY_CONFLICT` con botón "Recargar catálogo".
- [x] 4.5 Montar `AdminCatalog` en `/admin/catalogo` dentro de `frontend/src/App.jsx` reemplazando el placeholder y verificar con `npm run lint`.

## 5. Frontend: Admin Emprendedores (`/admin/emprendedores`)

- [x] 5.1 Crear `frontend/src/components/admin/MerchantFormModal.jsx` para crear (`POST /api/v1/admin/merchants`) y editar (`PATCH /api/v1/admin/merchants/{merchantId}`) emprendedores con sección de datos comerciales/internos (`brandName`, `skuPrefix`, `commissionPercentage`, `monthlySpaceFee`, `feeDueDay`, `contactPhone`, `contactEmail`, `notes` con aclaración de privacidad interna, `isActive`) y sección de perfil público (`publicBio`, `coverImageUrl` con preview chica, `location`, `instagramHandle`).
- [x] 5.2 Crear `frontend/src/pages/admin/AdminMerchants.jsx` con buscador, filtro activo/inactivo y tabla mostrando `brandName`, `skuPrefix`, `commissionPercentage`, `monthlySpaceFee`, `feeDueDay`, contacto y estado, conectado al modal de alta/edición.
- [x] 5.3 Montar `AdminMerchants` en `/admin/emprendedores` dentro de `frontend/src/App.jsx` reemplazando el placeholder y verificar con `npm run lint`.

## 6. Verificación integral final

- [x] 6.1 Ejecutar `./gradlew test` en `/backend` y verificar que toda la suite de tests de integración (Testcontainers `postgres:16-alpine`) pasa en verde.
- [x] 6.2 Ejecutar `npm run lint` y `npm run build` en `/frontend` y verificar build limpio sin errores ni warnings bloqueantes.
