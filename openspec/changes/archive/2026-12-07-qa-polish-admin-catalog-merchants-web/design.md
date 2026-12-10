# Design

## Context

El proyecto ya cuenta con los endpoints backend para productos, categorías, CSV por emprendedor y emprendedores, además del shell administrativo (`AdminLayout`) y la tienda pública conectada. Ver [proposal.md](proposal.md) para el motivo y alcance completo.

Limitaciones técnicas observadas en el código actual que guían este diseño:
1. `GET /api/v1/admin/products` solo acepta `merchantId`, `categoryId`, `isActive` y `q`, y la búsqueda `q` usa `cb.lower(...)` sensible a tildes.
2. `AdminMerchantCsvController` opera exclusivamente por emprendedor (`/api/v1/admin/merchants/{merchantId}/catalog/csv`), exporta UTF-8 con BOM y responde `422` con `rowErrors` en validaciones fallidas.
3. `PATCH /api/v1/admin/products/batch` requiere `id` + `version` por fila (`@Version`) y si recibe `imageUrl != null` sin `imageStatus`, resetea `imageStatus` a `PENDING_APPROVAL` o `NONE`.
4. `frontend/src/api/client.js` hoy asume cuerpos y respuestas JSON y no expone `rowErrors` de primer nivel en `ApiError`.

## Goals / Non-Goals

**Goals:**
- Garantizar búsqueda sin tildes compatible con Hibernate 7 + PostgreSQL 16 tanto en `bootRun` como en Testcontainers (`postgres:16-alpine`).
- Agregar filtros `stockSemaphore` e `imageStatus` en servidor para que la paginación administrativa sea exacta.
- Mantener el estado `dirtyRows` en `/admin/catalogo` libre de efectos colaterales (sin sobrescribir `imageStatus` accidentalmente y con manejo limpio de `409 CONCURRENCY_CONFLICT`).
- Alinear todos los payloads del frontend a los nombres reales de los DTOs del backend (`monthlySpaceFee`, `commissionPercentage`, `merchantId`, `file`, `overwriteMode`).

**Non-Goals:**
- No se agrega un endpoint backend de exportación CSV global multi-emprendedor (se resuelve en UI con mini-modal selector).
- No se introducen librerías externas de grillas ni de estado global adicionales en frontend.

## Decisions

### 1. Búsqueda insensible a tildes (`unaccent`) en PostgreSQL 16 + Hibernate 7
- **Decisión:** Crear `V7__enable_unaccent_extension.sql` con `CREATE EXTENSION IF NOT EXISTS unaccent;`. En `ProductSpecifications`, normalizar `q` en Java con `Normalizer.normalize(q.trim(), Normalizer.Form.NFD)` quitando `\p{InCombiningDiacriticalMarks}+` + `toLowerCase(Locale.ROOT)` para armar `pattern = "%" + normalized + "%"`, y comparar con `cb.like(cb.lower(cb.function("unaccent", String.class, root.get("name"))), pattern)` (y equivalente para `sku`) en `forAdminFilter`, `forPublicCatalog` y `forPosSearch`.
- **Alternativa descartada:** Invocar `unaccent(?)` sobre el bind parameter en SQL. En PostgreSQL, pasar un parámetro JDBC directo a `unaccent(?)` puede disparar ambigüedad de overload (`unaccent(text)` vs `unaccent(regdictionary, text)`). Normalizar `q` en Java elimina ese riesgo y ahorra una invocación SQL por fila.

### 2. Filtros `stockSemaphore` e `imageStatus` en `ProductSpecifications.forAdminFilter`
- **Decisión:** Agregar `@RequestParam(required = false) StockSemaphore stockSemaphore` y `@RequestParam(required = false) ImageStatus imageStatus` en `AdminProductController.listProducts` y traducirlos a predicados JPA Criteria replicando exactamente `StockSemaphore.calculate`:
  - `RED`: `stockAvailable <= 0`
  - `YELLOW`: `stockAvailable > 0 AND stockAvailable <= lowStockThreshold`
  - `GREEN`: `stockAvailable > lowStockThreshold`
- **Alternativa descartada:** Filtrar en frontend sobre la página actual de 20 ítems, lo cual rompería la paginación real.

### 3. Extensión de `frontend/src/api/client.js` para `FormData`, `Blob` y `rowErrors`
- **Decisión:**
  - En `apiFetch`, si `body instanceof FormData`, pasarlo directamente a `fetch` sin establecer `Content-Type` (el navegador agrega el `boundary` multipart).
  - Agregar helper `apiFetchBlob(path, options)` que envía `Authorization: Bearer <token>`, maneja `401` igual que `apiFetch`, parsea errores `application/problem+json` si `!response.ok` y devuelve `{ blob, response }`.
  - Exponer `this.rowErrors = rowErrors || null` en `ApiError` tomando `payload?.rowErrors`.
- **Alternativa descartada:** Duplicar llamadas `fetch` ad-hoc en los modales CSV (duplicaría manejo de auth, `401` y errores RFC 7807).

### 4. Estrategia `dirtyRows` en `/admin/catalogo`
- **Decisión:** Mantener `dirtyRows` como mapa `{ [productId]: { version, changes: { ... } } }` separado del array `products` recibido del servidor.
  - Cada edición inline compara el nuevo valor contra el valor original en `products`: si vuelve al original, elimina esa clave de `changes` (y si `changes` queda vacío, elimina `productId` de `dirtyRows`).
  - Al pulsar "Guardar cambios", se arma `{ items: Object.entries(dirtyRows).map(([id, { version, changes }]) => ({ id, version, ...changes })) }`. Nunca se incluye `imageUrl` si no fue editada.
  - Al recibir `200 OK`, se reemplazan las filas actualizadas en `products` (incorporando nueva `version` y `stockSemaphore`) y se vacía `dirtyRows`.
  - Ante `409` (`CONCURRENCY_CONFLICT`), se conserva la vista y se muestra un banner de error con botón "Recargar catálogo" que vuelve a pedir la página actual y limpia `dirtyRows`.
  - Antes de cambiar filtros o página con `Object.keys(dirtyRows).length > 0`, se solicita `window.confirm(...)`.

### 5. Descarga CSV y modularización de componentes en `/admin/catalogo` y `/admin/emprendedores`
- **Decisión:** Descomponer las nuevas pantallas en componentes enfocados bajo `frontend/src/components/admin/` (`ProductFormModal.jsx`, `CategoriesModal.jsx`, `CsvImportModal.jsx`, `CsvExportModal.jsx`, `MerchantFormModal.jsx`) y las páginas `AdminCatalog.jsx` y `AdminMerchants.jsx` bajo `frontend/src/pages/admin/`.
- Para la descarga CSV, como `CorsConfig` no expone `Content-Disposition`, el frontend construye un nombre de archivo legible `catalogo-${slugifyBrand(brandName)}.csv` a partir del emprendedor seleccionado.

### 6. Pulido QA de Tienda Pública
- **`Entrepreneurs.jsx`:** Alternar `pointer-events-none` en la cara frontal cuando `isFlipped === true` y en el dorso cuando `isFlipped === false`, conservando `e.stopPropagation()` en el `<Link>` de "Ver productos".
- **`StoreStatusBanner.jsx`:** Aplicar `sticky top-0 z-40` (debajo de `CartDrawer`/`CheckoutModal` en `z-50`) y copy explícito de "modo vidriera".
- **`CartDrawer.jsx`:** Disparar `refreshStatus()` en un `useEffect` cuando `isCartOpen` pasa a `true`, reforzando el copy de "modo vidriera" arriba del botón deshabilitado.
- **`CheckoutModal.jsx`:** Renderizar `Estimado para ${zoneName} (CP ${zip}): ${formatArs(estimatedPrice)} — se coordina aparte con Mili` cuando `matched === true` (y el CP ingresado también cuando no matchea).

## Risks / Trade-offs

- **Extensión `unaccent` en entornos PostgreSQL externos** → `CREATE EXTENSION IF NOT EXISTS unaccent;` requiere permisos de superusuario o `pg_read_all_data`/owner en la DB destino; en `postgres:16-alpine` local y Testcontainers el usuario por defecto es superusuario y funciona sin configuración extra.
- **Ediciones inline concurrentes con ventas POS/Web** → `PATCH /batch` es todo-o-nada y abortará con `409` si cualquiera de las filas modificadas cambió en paralelo. Mitigación: el mensaje explícito + botón "Recargar catálogo" deja a Milagros recuperar estado fresco en un clic.
- **CORS `Content-Disposition` no expuesto** → Mitigación: el frontend sintetiza el nombre de archivo amigable `catalogo-{marca}.csv` con los datos del emprendedor ya cargados en memoria.

## Migration Plan

1. Aplicar migración Flyway `V7__enable_unaccent_extension.sql` automáticamente al iniciar Spring Boot / Testcontainers.
2. Rollback: la extensión `unaccent` es aditiva y no altera tablas; revertir el código Java vuelve a `cb.lower(...)` sin pérdida de datos.
