# Proposal

## Why

El Panel de Administración de Las Mili y Una ya cuenta con autenticación, shell, dashboard financiero, catálogo editable/CSV y gestión de emprendedores, pero las cuatro secciones operativas restantes (`/admin/pos`, `/admin/ordenes`, `/admin/cuenta-corriente` y `/admin/envios`) siguen mostrando placeholders mientras sus endpoints de backend ya están completamente implementados. Este cambio cierra el Panel Admin en `/frontend` e incorpora dos mejoras de pulido QA detectadas sobre el Spec 3 (`<ConfirmDialog />` reutilizable y prevención de doble carga en importación CSV).

## What Changes

- **Pulido de QA sobre componentes compartidos y Catálogo:**
  - Crear el componente reutilizable `<ConfirmDialog />` (`frontend/src/components/admin/ConfirmDialog.jsx`) alineado a la paleta `@theme` y reemplazar los 3 `window.confirm` de `AdminCatalog.jsx` por este modal.
  - Actualizar `CsvImportModal.jsx` para que tras `200 OK` limpie el archivo seleccionado, oculte el botón *"Subir y procesar CSV"* y pase a una vista de éxito con el resumen (`createdCount` / `updatedCount`), botón principal **"Listo"** y acción secundaria **"Cargar otro archivo"**.
- **Extensión de cliente HTTP administrativo (`frontend/src/api/adminApi.js`):**
  - Incorporar las funciones para POS, Órdenes Admin (convirtiendo filtros `from`/`to` locales AR `YYYY-MM-DD` a `Instant` ISO-8601 `-03:00`), Cuenta Corriente (balances, extracto paginado con `LocalDate`, payouts, ajustes manuales, exportación CSV vía `apiFetchBlob`) y Zonas de Envío Admin.
- **Caja POS y Reservas IG Live (`/admin/pos`):**
  - Implementar buscador rápido de productos POS (`GET /api/v1/admin/pos/products`) con filtro opcional por emprendedor, atajo `Enter` para agregar directo por SKU exacto, carrito POS validado contra `stockAvailable` y dos flujos de cierre: **Venta Presencial** (`POST /api/v1/admin/pos/sales`) y **Reserva IG Live** (`POST /api/v1/admin/pos/reservations`) con `@usuario` como campo principal, presets de vencimiento y acceso rápido a WhatsApp si se registró teléfono.
- **Bandeja de Órdenes (`/admin/ordenes`) y vínculos desde Dashboard:**
  - Implementar listado paginado sincronizado con `useSearchParams`, badges de los estados reales del backend (destacando `isReservationOverdue`), drawer de detalle con ítems/envío/WhatsApp y acciones operativas exactas (`confirm-payment`, `PATCH /status`, `POST /cancel`) protegidas con `<ConfirmDialog />`.
  - Conectar las tarjetas de alertas operativas de `AdminDashboard.jsx` (`ordersPendingDispatch`, `ordersWithStockConflict`, `overdueIgLiveReservations`) hacia `/admin/ordenes?status=...`.
- **Cuenta Corriente de Emprendedores (`/admin/cuenta-corriente`):**
  - Implementar vista maestro-detalle con listado consolidado de saldos (`GET /api/v1/admin/ledger/balances`), extracto paginado por emprendedor (`GET /api/v1/admin/merchants/{merchantId}/ledger`) filtrable por `entryType` y fechas `LocalDate`, descarga de extracto CSV, modal **"Registrar Pago / Liquidación"** (con botón *"Liquidar saldo total"*, selector de medio de pago prefijado en `notes` e `idempotencyKey` estable por sesión del modal) y modal **"Registrar Ajuste Manual"**.
- **Zonas de Envío (`/admin/envios`) y cierre de rutas:**
  - Implementar probador rápido de código postal (`GET /api/v1/public/shipping/estimate`), listado de zonas con desactivación (`DELETE` con `<ConfirmDialog />`) y reactivación (`PATCH { isActive: true }`), y modal Crear/Editar Zona con ayuda visual de sintaxis y prioridades.
  - Montar las 4 páginas reales en `App.jsx` y eliminar `AdminPlaceholder.jsx`.

## Capabilities

### New Capabilities
- `admin-pos-web`: Interfaz `/admin/pos` para búsqueda rápida de productos POS, carrito presencial, ventas en mostrador (`IN_STORE`) y creación de reservas de Instagram Live (`RESERVED_IG_LIVE`).
- `admin-orders-web`: Bandeja operativa `/admin/ordenes` con filtros sincronizados en URL, detalle completo de orden y ejecución segura de transiciones de despacho, cobro de reservas, resolución de conflictos y anulaciones.
- `admin-ledger-web`: Interfaz maestro-detalle `/admin/cuenta-corriente` para consultar saldos consolidados, extractos paginados por emprendedor, registrar liquidaciones y ajustes manuales idempotentes, y exportar extractos CSV.
- `admin-shipping-zones-web`: Interfaz `/admin/envios` para probar estimación por código postal y administrar zonas de envío (alta, edición, prioridad, patrones y activación/desactivación).

### Modified Capabilities
- `admin-catalog-csv-categories-web`: Reemplaza las confirmaciones nativas del navegador por `<ConfirmDialog />` en los guardias de cambios sin guardar e incorpora vista de éxito anti doble carga en `CsvImportModal.jsx`.
- `admin-dashboard-and-fees-web`: Conecta las tarjetas de alertas operativas de órdenes (`ordersPendingDispatch`, `ordersWithStockConflict`, `overdueIgLiveReservations`) a `/admin/ordenes` con el filtro `status` preaplicado en la URL.

## Impact

- **Frontend únicamente (`/frontend`, JSX puro, sin cambios en `/backend` ni en base de datos):**
  - Nuevos archivos: `ConfirmDialog.jsx`, `AdminPos.jsx`, `AdminOrders.jsx`, `AdminLedger.jsx`, `AdminShippingZones.jsx` y sus modales/drawers específicos en `frontend/src/components/admin/`.
  - Archivos modificados: `adminApi.js`, `dateAr.js`, `App.jsx`, `AdminDashboard.jsx`, `AdminCatalog.jsx`, `CsvImportModal.jsx`.
  - Archivo eliminado: `frontend/src/pages/admin/AdminPlaceholder.jsx`.
- **APIs consumidas:** Endpoints existentes de `/api/v1/admin/pos/**`, `/api/v1/admin/orders/**`, `/api/v1/admin/ledger/balances`, `/api/v1/admin/merchants/{id}/ledger/**`, `/api/v1/admin/shipping-zones/**` y `/api/v1/public/shipping/estimate`.
