# Design

## Context

El backend ya implementa todos los endpoints necesarios para autenticación (`POST /api/v1/auth/login`, `GET /api/v1/auth/me`), cambio de modo operativo (`PATCH /api/v1/admin/store/operational-mode`), métricas/rankings (`GET /api/v1/admin/dashboard/summary`, `GET /api/v1/admin/dashboard/rankings`) y cuotas mensuales (`GET /api/v1/admin/fees`, `POST /api/v1/admin/merchants/{merchantId}/fees/pay`). En el frontend ya existen `frontend/src/api/client.js`, `StoreStatusContext`, `CartContext`, `Login.jsx` (maquetado sin integración) y la paleta `@theme` en `index.css`. Véase `proposal.md` para la motivación y alcance.

## Goals / Non-Goals

**Goals:**
- Establecer la infraestructura de autenticación JWT, cliente API autenticado y layouts separados (`PublicLayout` vs `AdminLayout`) reutilizable por Front Specs 3 y 4.
- Entregar el Dashboard `/admin` completo con KPIs, alertas en tiempo real, gráfico diario SVG propio sin dependencias externas, rankings y control/cobro de cuotas mensuales con recordatorio WhatsApp.
- Mantener 100% de coherencia visual con `@theme` (`primary-400`, `Lexend`, `Roboto`, `lucide-react`) y asegurar datos demo realistas en el mes calendario actual AR sin romper tests existentes.

**Non-Goals:**
- Implementar las vistas operativas de POS, Órdenes, Catálogo/CSV, Emprendedores, Cuenta Corriente o Zonas de Envío (quedan como rutas navegables con vista `AdminPlaceholder` para Front Specs 3 y 4).
- Agregar librerías externas de gráficos, estado global pesado o flujos de registro/recuperación de contraseña.

## Decisions

1. **Cliente HTTP con token y callback global de `401` (`frontend/src/api/client.js`):**
   - *Decisión:* Centralizar la lectura del JWT desde `localStorage` (clave `miliuna_admin_token`) y un callback registrable `setUnauthorizedHandler(fn)` dentro de `client.js`. Si `!response.ok && response.status === 401` y la ruta NO es `/api/v1/auth/login`, el handler global **solo limpia el token y el estado de `AuthContext`** (sin forzar `window.location` ni `navigate("/login")`), dejando que `ProtectedAdminRoute` redirija a `/login` únicamente cuando el usuario esté dentro de `/admin/**`. Así un JWT expirado nunca expulsa a un visitante de la tienda pública (`/`).
   - *Alternativa considerada:* Redirigir globalmente a `/login` desde el handler de `401`. Descartada porque un token vencido en `localStorage` al cargar `/` dispararía `GET /api/v1/auth/me` -> `401` y sacaría al usuario de la tienda pública.

2. **Separación de rutas públicas y administrativas en `App.jsx`:**
   - *Decisión:* Envolver las rutas públicas dentro de un `<Route element={<PublicLayout />}>` (que renderiza `<StoreStatusBanner />`, `<Outlet />`, `<CartDrawer />` y `<CheckoutModal />`), manteniendo `/login` fuera y `/admin/**` bajo `<ProtectedAdminRoute>` + `<AdminLayout />`.
   - *Alternativa considerada:* Condicionar `useLocation()` dentro de `App.jsx`. Descartada porque el patrón de layout routes de React Router 7 es más limpio y escalable.

3. **Sincronización del Modo Operativo (`StoreStatusContext`):**
   - *Decisión:* No existe `GET /api/v1/admin/store/operational-mode`; `StoreStatusContext` ya hidrata el estado desde `GET /api/v1/public/store/status`. Agregamos `setStoreStatus(statusResponse)` en `StoreStatusContext` para que `AdminLayout` actualice el estado inmediatamente con la respuesta de `PATCH /api/v1/admin/store/operational-mode` (evitando un refetch extra).

4. **Fechas en horario Argentina en el Frontend (`frontend/src/utils/dateAr.js`):**
   - *Decisión:* Calcular "hoy" y "día 1 del mes actual" y `YYYY-MM` usando `Intl.DateTimeFormat("en-CA", { timeZone: "America/Argentina/Buenos_Aires", year: "numeric", month: "2-digit", day: "2-digit" })` para evitar desfases de medianoche cuando el navegador esté en otra zona horaria.

5. **Gráfico Diario SVG propio (`DailySalesChart.jsx`):**
   - *Decisión:* Construir un componente SVG responsivo con barras verticales en `primary-400` (`#E60049`), líneas de grilla horizontales con 4 marcas en ARS, etiquetas `dd/MM` espaciadas dinámicamente según longitud del rango, protección contra división por cero (`const safeMax = Math.max(maxRevenue, 1)` + aviso visual cuando `maxRevenue === 0` para no producir `NaN` en coordenadas/alturas) y estado `activeIndex` (hover/focus) que posiciona un tooltip accesible con fecha, facturación en ARS y cantidad de órdenes.
   - *Alternativa considerada:* Instalar `recharts` o `chart.js`. Descartada por peso de bundle y posibles peer-dep warnings con React 19 + Vite 8.

6. **Exposición de `contactPhone` en `MerchantFeeStatusResponse`:**
   - *Decisión:* En `MerchantFeeService.listFeesForYearMonth`, ya se ejecuta `merchantRepository.findAllById(merchantIds)`. Cambiar el mapa `Map<UUID, String>` a `Map<UUID, Merchant>` permite incluir `contactPhone` directamente en `MerchantFeeStatusResponse` sin queries adicionales y de forma 100% retrocompatible.

7. **Idempotencia y fechas seguras en `DemoDataSeeder`:**
   - *Decisión:*
     - Hacer backfill de `contactPhone` en los 5 emprendedores demo existentes cuando venga `null` o vacío (sin requerir recrear el contenedor de PostgreSQL).
     - Usar una guarda idempotente basada en números de orden deterministas (ej. `DEMO-2026-001`..`DEMO-2026-010` o chequeando `orderRepository.findByStoreIdAndOrderNumber(...)` / prefijo `DEMO-`) para insertar las ~10 órdenes del mes actual AR.
     - Distribuir las fechas de pago dentro de `[dia 1 del mes actual AR .. hoy AR]` mediante `int day = 1 + ((i * maxOffset) / totalOrders)` (si hoy es día 1, todas caen en día 1 del mes actual), garantizando que nunca se escapen al mes anterior.
     - Insertar `Order`, `OrderItem` y `MerchantLedgerEntry` (`SALE_CREDIT`) directamente vía repositorios sin descontar `Product.stockAvailable`, preservando exactamente `stockAvailable = 0` y `stockAvailable = 1` validados por `DemoModeIntegrationTest`.
     - Insertar 2 `MerchantFeePayment` (`CASH` y `TRANSFER_QR`) para el período `ArgentinaTime.currentYearMonthAr().toString()` verificando antes con `existsByStoreIdAndMerchantIdAndBillingPeriod`.

## Risks / Trade-offs

- **Primer día del mes calendario AR en `DemoDataSeeder`:** Si se corre la demo el día 1 de un mes, las órdenes demo se concentran en un solo día del gráfico diario → *Mitigación:* La fórmula de distribución acota siempre al rango `[1 .. todayAr.getDayOfMonth()]`, asegurando que todas las órdenes entren en el rango default del Dashboard; el gráfico SVG maneja correctamente series de 1 solo punto.
- **Ordenes demo en `DemoModeIntegrationTest`:** Agregar órdenes demo no debe afectar el stock inicial de `ANA-TAZ02`, `ANA-CUE03` (`stockAvailable = 1`) ni `TEJ-IND03` (`stockAvailable = 0`) → *Mitigación:* El seeder persiste las órdenes demo históricamente sin mutar `Product.stockAvailable` y se verifica en `DemoModeIntegrationTest`.
- **Cambio de firma en el record `MerchantFeeStatusResponse`:** Si algún test o servicio Java instancia el record posicionalmente, requiere actualizar el constructor → *Mitigación:* Verificar todas las referencias con búsqueda en `/backend` y validar con `./gradlew test`.
