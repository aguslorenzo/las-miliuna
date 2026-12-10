# Tasks

## 1. Pulido de QA (ConfirmDialog y CsvImportModal)

- [x] 1.1 Crear `frontend/src/components/admin/ConfirmDialog.jsx` con estética `@theme`, soporte de tonos (`primary`, `danger`, `warning`), estado `loading`, accesibilidad (`role="dialog"`, `aria-modal`) y cierre seguro con Escape/Cancel; verificar que compila y exporta `ConfirmDialog`.
- [x] 1.2 Reemplazar los 3 `window.confirm` de `frontend/src/pages/admin/AdminCatalog.jsx` (debounce de búsqueda, `confirmDiscardIfDirty` y guardia restante) por `<ConfirmDialog />` preservando la cancelación segura de filtros/búsqueda; verificar con búsqueda de texto que no queden llamadas a `window.confirm` en `AdminCatalog.jsx`.
- [x] 1.3 Actualizar `frontend/src/components/admin/CsvImportModal.jsx` para que tras un `200 OK` limpie `file` (y resetee el `<input type="file">`), oculte el formulario y el botón *"Subir y procesar CSV"*, y muestre la vista de éxito con `createdCount`/`updatedCount`, botón principal **"Listo"** (cierra el modal) y secundario **"Cargar otro archivo"** (reinicia el estado); verificar revisando el flujo de estado en el componente.

## 2. Helpers de Fechas AR y Extensión del Cliente HTTP Admin

- [x] 2.1 Extender `frontend/src/utils/dateAr.js` con `arDateStartToIsoInstant`, `arDateEndToIsoInstant`, `formatDateTimeAr` y `buildWhatsappUrl` (reutilizando `sanitizePhoneDigits`), además de un helper seguro `generateIdempotencyKey` con `crypto.randomUUID()` y fallback; verificar los formatos resultantes (`-03:00` para `Instant` y `dd/MM/yyyy HH:mm` AR).
- [x] 2.2 Extender `frontend/src/api/adminApi.js` con los endpoints reales de POS (`searchPosProducts`, `createPosSale`, `createPosReservation`), Órdenes (`listAdminOrders` convirtiendo `from`/`to` locales AR a `Instant`, `getAdminOrderDetail`, `updateAdminOrderStatus`, `confirmAdminOrderPayment`, `cancelAdminOrder`), Cuenta Corriente (`getLedgerBalances`, `getMerchantLedger` con `LocalDate`, `registerMerchantPayout`, `registerMerchantAdjustment`, `exportMerchantLedgerCsv` vía `apiFetchBlob`) y Zonas de Envío (`listAdminShippingZones`, `createAdminShippingZone`, `updateAdminShippingZone`, `deactivateAdminShippingZone`); verificar que cada ruta y parámetro coincida con los controllers de `/backend`.

## 3. Caja POS Presencial y Reservas IG Live (`/admin/pos`)

- [x] 3.1 Implementar `frontend/src/pages/admin/AdminPos.jsx` con buscador conectado a `GET /api/v1/admin/pos/products`, filtro opcional por emprendedor, paginación y atajo `Enter` para agregar directo al carrito POS si el texto coincide con un SKU exacto (validando `stockAvailable`); verificar el manejo de stock agotado y límite máximo por ítem.
- [x] 3.2 Implementar en `AdminPos.jsx` el panel lateral de carrito POS (cantidades editables, subtotal ARS) con dos modos: **Venta Presencial** (`POST /api/v1/admin/pos/sales` con `CASH`/`CARD`/`TRANSFER_QR`, `customerName`, `customerPhone`, `notes`) y **Reserva IG Live** (`POST /api/v1/admin/pos/reservations` con `@usuario` como campo principal y foco rápido, sin email, campos opcionales secundarios y presets de `reservationExpiresAt`), comprobante de éxito con link WhatsApp si hay teléfono y botón **"Nueva venta"**, y recuperación automática ante `409 Conflict` refrescando stock POS.

## 4. Bandeja de Órdenes (`/admin/ordenes`) y Alertas del Dashboard

- [x] 4.1 Actualizar `frontend/src/pages/admin/AdminDashboard.jsx` para que las tarjetas de alertas operativas naveguen a `/admin/ordenes?status=PAID_PENDING_DISPATCH`, `/admin/ordenes?status=PAID_STOCK_CONFLICT` y `/admin/ordenes?status=RESERVED_IG_LIVE`; verificar los enlaces exactos en los 3 `<AlertBadgeCard />`.
- [x] 4.2 Implementar `frontend/src/components/admin/OrderDetailDrawer.jsx` conectado a `GET /api/v1/admin/orders/{orderId}` mostrando ítems, montos ARS, método de pago, tipo de entrega, dirección de envío, acceso rápido a WhatsApp si hay teléfono y acciones estrictas por estado (`confirm-payment` deshabilitando/destildando `immediatePickup` cuando `fulfillmentType === 'SHIPPING'`, `PATCH /status` para `READY_FOR_PICKUP`/`SHIPPED`/`COMPLETED`/`PAID_STOCK_CONFLICT`, y `POST /cancel` según canal/estado) protegidas con `<ConfirmDialog />`.
- [x] 4.3 Implementar `frontend/src/pages/admin/AdminOrders.jsx` con listado paginado conectado a `GET /api/v1/admin/orders` sincronizado con `useSearchParams` (`status`, `channel`, `q`, `from`, `to`, `page`), badges para todos los estados reales destacando visualmente `isReservationOverdue`, e integración con `OrderDetailDrawer` refrescando la tabla tras cada operación.

## 5. Cuenta Corriente, Liquidaciones y Ajustes (`/admin/cuenta-corriente`)

- [x] 5.1 Implementar `frontend/src/components/admin/PayoutModal.jsx` conectado a `POST /api/v1/admin/merchants/{merchantId}/ledger/payouts` con botón **"Liquidar saldo total"**, validación `> 0` y `<= currentBalance`, selector opcional de medio de pago prefijado en `notes` (`[Transferencia] ...`), e `idempotencyKey` generado al abrir el modal y regenerado solo si cambia el monto (nunca en submit).
- [x] 5.2 Implementar `frontend/src/components/admin/ManualAdjustmentModal.jsx` conectado a `POST /api/v1/admin/merchants/{merchantId}/ledger/adjustments` con monto positivo o negativo (`!= 0`), motivo obligatorio (`reason`) y la misma política estricta de `idempotencyKey` estable por apertura/cambio de monto.
- [x] 5.3 Implementar `frontend/src/pages/admin/AdminLedger.jsx` en formato maestro-detalle: saldos consolidados (`GET /api/v1/admin/ledger/balances`), extracto paginado del emprendedor seleccionado (`GET /api/v1/admin/merchants/{merchantId}/ledger`) filtrable por `entryType` (`SALE_CREDIT`, `SALE_REVERSAL`, `PAYOUT_DEBIT`, `MANUAL_ADJUSTMENT`) y rango `LocalDate` (`from`/`to`), botón **"Descargar Extracto (CSV)"** vía `apiFetchBlob`, botón **"Registrar Pago / Liquidación"** deshabilitado si `currentBalance <= 0`, botón **"Registrar ajuste manual"**, y refresco dual (extracto + saldos) tras cada mutación.

## 6. Zonas de Envío (`/admin/envios`) y Cierre del Panel Admin

- [x] 6.1 Implementar `frontend/src/components/admin/ShippingZoneFormModal.jsx` para crear (`POST`) y editar (`PATCH`) zonas de envío con validación de campos y ayuda visual de sintaxis de patrones (`7000`, `7000-7099`, `70*`, `*`) y prioridad (*mayor prioridad gana primero*).
- [x] 6.2 Implementar `frontend/src/pages/admin/AdminShippingZones.jsx` con la cajita superior **"Probar código postal"** (`estimateShipping` de `publicApi.js`), listado de zonas (`GET /api/v1/admin/shipping-zones`) con filas inactivas atenuadas y acción **"Reactivar"** (`PATCH { isActive: true }`), y **"Desactivar"** (`DELETE`) confirmado con `<ConfirmDialog />`.
- [x] 6.3 Montar `AdminPos`, `AdminOrders`, `AdminLedger` y `AdminShippingZones` en `frontend/src/App.jsx` y eliminar `frontend/src/pages/admin/AdminPlaceholder.jsx`; verificar que no queden referencias a `AdminPlaceholder` en todo `/frontend`.

## 7. Verificación Final de Calidad

- [x] 7.1 Ejecutar `npm run lint` y `npm run build` en `/frontend` y verificar salida exitosa con cero errores y sin warnings bloqueantes.
