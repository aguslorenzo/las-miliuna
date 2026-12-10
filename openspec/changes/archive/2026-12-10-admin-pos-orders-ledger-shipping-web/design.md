# Design

## Context

El Panel Admin en `/frontend` (React 19, Vite 8, Tailwind CSS v4 con tokens `@theme`, React Router 7, `lucide-react`, JSX puro) ya cuenta con `AdminLayout`, `ProtectedAdminRoute`, `adminApi.js`, `client.js` (`apiFetch` y `apiFetchBlob`), `formatters.js` (`formatArs`) y `dateAr.js` (`sanitizePhoneDigits` y helpers de fechas AR). Todos los endpoints de backend para POS, Órdenes Admin, Cuenta Corriente/Ledger y Zonas de Envío están implementados y operativos. Ver `proposal.md` para la motivación y el alcance completo.

## Goals / Non-Goals

**Goals:**
- Reutilizar un único componente `<ConfirmDialog />` en toda acción destructiva, financiera o de descarte de cambios en el Panel Admin.
- Mantener la arquitectura modular existente: una página por ruta en `frontend/src/pages/admin/`, modales/drawers específicos en `frontend/src/components/admin/` y todas las llamadas HTTP centralizadas en `frontend/src/api/adminApi.js` (reutilizando `estimateShipping` de `publicApi.js` para el probador de CP).
- Garantizar alineación exacta con los contratos reales del backend (fechas `Instant` vs `LocalDate`, matriz de transiciones de órdenes, `idempotencyKey` estable en payouts/ajustes, enums reales `PAYOUT_DEBIT`, `READY_FOR_PICKUP`, `SHIPPED`, `COMPLETED`).
- Eliminar por completo `AdminPlaceholder.jsx` y pasar `npm run lint` + `npm run build` sin errores.

**Non-Goals:**
- Modificar código, DTOs, endpoints o migraciones en `/backend`.
- Introducir librerías de estado global (Redux/Zustand) o UI kits externos; se continúa con hooks de React, Tailwind v4 `@theme` e íconos `lucide-react`.
- Soportar impresión térmica nativa o lectura hardware USB-HID distinta a un teclado/escáner estándar (el atajo `Enter` sobre el input de búsqueda cubre escáneres USB que emulan teclado).

## Decisions

### 1. `<ConfirmDialog />` controlado por props y tono semántico
- **Decisión:** Implementar `frontend/src/components/admin/ConfirmDialog.jsx` como componente controlado (`open`, `title`, `description`, `confirmLabel`, `cancelLabel`, `tone` = `"primary" | "danger" | "warning"`, `loading`, `onConfirm`, `onCancel`, y soporte opcional de `children` para notas/motivo cuando sea necesario o uso limpio de solo confirmación).
- **Por qué:** Permite reemplazar los 3 `window.confirm` de `AdminCatalog.jsx` con un único estado `{ open, title, description, onConfirm }` y reutilizarlo en cancelación de órdenes, resolución de conflictos, desactivación de zonas de envío y confirmaciones financieras.
- **Alternativa descartada:** Un `ConfirmContext` imperativo global con Promises; agrega complejidad innecesaria cuando cada pantalla ya maneja sus modales declarativamente.

### 2. Prevención de doble carga en `CsvImportModal.jsx`
- **Decisión:** Cuando `importMerchantCatalogCsv` resuelve `200 OK`, limpiar `file` (`setFile(null)`), incrementar un `fileInputKey` para resetear el `<input type="file">`, guardar `summary` y renderizar una vista condicional exclusiva de éxito (ocultando el `<form>` y el botón *"Subir y procesar CSV"*). Mostrar **"Listo"** (cierra el modal) y **"Cargar otro archivo"** (resetea `summary`, `file`, `errorMessage`, `rowErrors`).
- **Por qué:** Elimina completamente el riesgo de re-subir el mismo CSV en modo reposición (`overwriteMode=false`), lo que duplicaría stock.

### 3. Conversión de fechas AR a `Instant` en `adminApi.js` (Órdenes) vs `LocalDate` (Ledger)
- **Decisión:** Agregar helpers en `dateAr.js`: `arDateStartToIsoInstant(yyyyMmDd)` -> `${d}T00:00:00-03:00` y `arDateEndToIsoInstant(yyyyMmDd)` -> `${d}T23:59:59.999-03:00`. `listAdminOrders` aplica estos helpers cuando recibe `from` / `to` en formato `YYYY-MM-DD`, mientras `getMerchantLedger` y `exportMerchantLedgerCsv` envían `YYYY-MM-DD` directo (Spring espera `LocalDate`).
- **Por qué:** Argentina usa UTC-03:00 sin horario de verano; `java.time.Instant.parse` / Spring ISO conversion acepta offsets `-03:00` y cubre exactamente el día comercial argentino sin desfasar ventas nocturnas.

### 4. Flujo ágil en Caja POS (`/admin/pos`)
- **Decisión:** Layout de 2 columnas en desktop (`grid-cols-1 lg:grid-cols-12`, catálogo 7 cols + carrito/checkout 5 cols) con tabs claros en el panel derecho: **"Venta Presencial"** y **"Reserva IG Live"**.
  - Al presionar `Enter` en el buscador con texto no vacío: consultar `GET /api/v1/admin/pos/products?sku=<texto>&size=5`. Si hay coincidencia exacta (`content.length >= 1` y SKU coincide), agregar 1 unidad al carrito (validando `qty + 1 <= stockAvailable`), mostrar feedback breve y limpiar/seleccionar el input. Si no hay match exacto por SKU, dejar el resultado normal por `q`.
  - En modo **Reserva IG Live**, enfocar `customerIgHandle` al cambiar de tab; ofrecer botones rápidos de vencimiento (`Sin vencimiento`, `+24h`, `+48h`, `+72h`, `Personalizado`) que calculan un `Instant` ISO para `reservationExpiresAt`.
  - Tras `201 Created`, reemplazar el panel derecho por un comprobante limpio con número de orden, total ARS, botón WhatsApp (`wa.me`) si hay teléfono y botón **"Nueva venta / operación"**.
  - Ante `409 Conflict`, conservar el carrito para que el operador ajuste cantidades y disparar recarga automática de `GET /api/v1/admin/pos/products`.

### 5. Bandeja de Órdenes (`/admin/ordenes`) sincronizada con URL y máquina de estados estricta
- **Decisión:** Leer y escribir `status`, `channel`, `q`, `from`, `to` y `page` directamente en `useSearchParams()`. El drawer `OrderDetailDrawer.jsx` recibe `orderId`, carga `GET /api/v1/admin/orders/{orderId}` y calcula las acciones visibles estrictamente según `order.status` y `order.channel`:
  - `RESERVED_IG_LIVE`: formulario inline/colapsable de **Confirmar pago** (`paymentMethod`, `fulfillmentType`, `immediatePickup` forzado a `false` y deshabilitado cuando `fulfillmentType === "SHIPPING"`) + botón **Cancelar reserva**.
  - `PAID_PENDING_DISPATCH`: botones de avance (`READY_FOR_PICKUP`, `SHIPPED`, `COMPLETED`) + **Anular** solo si `channel === "ONLINE_IG_LIVE"`.
  - `READY_FOR_PICKUP` / `SHIPPED`: botón **Marcar como Completada** (`COMPLETED`).
  - `PAID_STOCK_CONFLICT`: botones **Resolver como Completada** y **Cancelar orden** (ambos vía `PATCH /status` con notas opcionales y `<ConfirmDialog />`).
  - `IN_STORE` + `COMPLETED`: botón **Anular venta** (`POST /cancel` con motivo opcional y `<ConfirmDialog />`).
- **Por qué:** Evita mostrar botones que el backend rechazaría con `409 Conflict` y garantiza deep-linking inmediato desde `AdminDashboard.jsx`.

### 6. Cuenta Corriente maestro-detalle (`/admin/cuenta-corriente`) e idempotencia estricta
- **Decisión:** Layout maestro-detalle (`lg:grid-cols-12`: lista de emprendedores con saldo 4–5 cols + panel de extracto del emprendedor seleccionado 7–8 cols, auto-seleccionando el primero con saldo > 0 o el primero de la lista).
  - Separar los modales en `PayoutModal.jsx` y `ManualAdjustmentModal.jsx`.
  - **Idempotencia:** En ambos modales, generar `idempotencyKey` con `crypto.randomUUID()` en un `useEffect` al abrir el modal (`open === true`) y regenerarlo únicamente cuando el usuario edita el campo `amount` (vía handler de cambio de monto), nunca dentro de `handleSubmit`. De este modo, reintentos de red o dobles clics accidentales sobre el mismo monto reenvían la misma clave y el backend devuelve el movimiento existente sin duplicarlo.
  - En `PayoutModal.jsx`, el selector de medio de pago (`Transferencia`, `Efectivo`, `Otro`) es puramente de UI y compone `notes = trimmedNote ? \`[${method}] ${trimmedNote}\` : \`[${method}]\``.
  - Tras confirmar payout o ajuste, refrescar en paralelo `getLedgerBalances()` y `getMerchantLedger(...)`.

### 7. Zonas de Envío (`/admin/envios`)
- **Decisión:** Cabecera con probador de CP llamando a `estimateShipping(zipCode)` de `publicApi.js` (muestra zona ganadora + precio ARS o etiqueta de envío a coordinar). Debajo, tabla de zonas con badge activo/inactivo, filas inactivas atenuadas (`opacity-60`) con acción **"Reactivar"** (`PATCH { isActive: true }`), y modal `ShippingZoneFormModal.jsx` con cuadro explicativo de patrones (`7000`, `7000-7099`, `70*`, `*`) y prioridad.

## Risks / Trade-offs

- **[Risk] Desincronización de `searchInput` y `useSearchParams` en `/admin/ordenes`** → Mantener un estado local `searchInput` con debounce (300ms) que actualiza `q` en `searchParams` y resetea `page=0`, sincronizándolo si cambia el `q` de la URL por navegación externa.
- **[Risk] `crypto.randomUUID()` en contextos HTTP no seguros durante desarrollo local por IP LAN** → Proveer un pequeño fallback determinista/aleatorio (`generateIdempotencyKey()`) que use `crypto.randomUUID()` si está disponible y caiga a timestamp + random hex si no.
- **[Risk] `shippingAddress` en `AdminOrderDetailResponse` es un `Map<String, Object>` flexible** → Renderizar defensivamente los campos conocidos (`street`, `number`, `floor`, `apartment`, `city`, `province`, `zipCode`, `notes`) y mostrar cualquier clave extra si existiera, sin romper si el objeto es `null` o parcial.
- **[Risk] Descarga CSV sin `Content-Disposition` accesible por CORS** → `apiFetchBlob` ya extrae el nombre de `Content-Disposition` y provee fallback; asignar un fallback descriptivo `extracto-${slug}.csv` cuando no venga header.
