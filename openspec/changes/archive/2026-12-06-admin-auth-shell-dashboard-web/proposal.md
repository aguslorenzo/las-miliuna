# Proposal

## Why

La tienda pública ya está operativa (Front Spec 1) y el backend completo de administración, métricas y cuotas ya está disponible, pero todavía no existe una interfaz administrativa autenticada para que Milagros inicie sesión, controle el modo operativo del local y consulte la salud financiera y operativa diaria del negocio. Construir ahora la autenticación admin, el shell del panel, el dashboard de métricas y el control de cuotas habilita la demo completa de gestión y sienta la base navegable para los módulos de POS, Órdenes, Catálogo y Cuenta Corriente (Front Specs 3 y 4).

## What Changes

- **Autenticación Admin, Cliente API y Layouts en `/frontend`:**
  - Extender `frontend/src/api/client.js` para inyectar automáticamente `Authorization: Bearer <token>` y manejar respuestas `401 Unauthorized` cerrando sesión y redirigiendo a `/login` (excluyendo `POST /api/v1/auth/login` para mostrar errores `ProblemDetail` en el formulario).
  - Crear `AuthContext` (persistencia de JWT en `localStorage`, hidratación con `GET /api/v1/auth/me`) y guard `ProtectedAdminRoute` que valida sesión activa y rol `ADMIN`.
  - Separar rutas públicas en un `PublicLayout` (`StoreStatusBanner`, `CartDrawer`, `CheckoutModal`) para aislar visualmente `/login` y `/admin/**`, y exponer `setStoreStatus` en `StoreStatusContext`.
  - Adaptar `Login.jsx` (corrigiendo la ruta de `background-login.png`, eliminando links muertos y conectando `POST /api/v1/auth/login`) y crear `AdminLayout.jsx` con barra superior magenta, switch interactivo de modo operativo (`PATCH /api/v1/admin/store/operational-mode`), enlace "Ver tienda", pill de usuario, cierre de sesión y sidebar colapsable con vistas placeholder para Front Specs 3 y 4.
- **Dashboard de Métricas y Control de Cuotas en `/admin`:**
  - Implementar selector de rango de fechas (`from`/`to`, default mes calendario actual AR) conectado a `GET /api/v1/admin/dashboard/summary` y `GET /api/v1/admin/dashboard/rankings`.
  - Implementar 4 tarjetas KPI (Ventas Totales + Ingresos Propios, Desglose por Método de Pago, Desglose por Canal de Venta, Transacciones + Ticket Promedio), bloque de Alertas Operativas en Tiempo Real, gráfico SVG propio `<DailySalesChart />` (cero librerías externas) y bloque de Rankings (Top Emprendedores y Top Productos).
  - Integrar la tabla de Control de Cuotas Mensuales (`GET /api/v1/admin/fees?period=YYYY-MM`) con modal "Cobrar" (`POST /api/v1/admin/merchants/{merchantId}/fees/pay` refrescando cuotas + summary en vivo) y botón "Notificar" vía `https://wa.me/{digits}?text=...`.
- **Ajustes Acotados en `/backend`:**
  - Exponer `contactPhone` en `MerchantFeeStatusResponse` (`GET /api/v1/admin/fees`) de forma retrocompatible.
  - Enriquecer `DemoDataSeeder` (estrictamente idempotente y sin alterar el stock inicial validado por tests) con teléfonos de contacto, ~10 órdenes demo dentro del mes calendario actual en horario Argentina (cubriendo los 3 canales, 4 métodos de pago, órdenes pendientes de despacho y 1 reserva IG Live vencida) con sus `OrderItem` y `SALE_CREDIT` en ledger, más 2 cuotas mensuales cobradas del mes actual.

## Capabilities

### New Capabilities
- `admin-auth-and-shell-web`: Autenticación JWT administrativa en el frontend (`/login`, `AuthContext`, `ProtectedAdminRoute`, cliente HTTP autenticado con manejo global de `401`), separación de `PublicLayout` vs `AdminLayout`, switch de modo operativo sincronizado con `StoreStatusContext` y navegación lateral del panel.
- `admin-dashboard-and-fees-web`: Dashboard administrativo `/admin` con filtro de período en horario Argentina, 4 tarjetas KPI, alertas operativas en tiempo real, gráfico SVG propio de evolución diaria de ventas, rankings del período y control interactivo de cuotas mensuales con cobro y recordatorio WhatsApp.

### Modified Capabilities
- `merchant-monthly-fee-tracking`: Incluir `contactPhone` del emprendedor en la respuesta de `GET /api/v1/admin/fees` (`MerchantFeeStatusResponse`).
- `demo-environment-and-payment-simulator`: Extender el seeder idempotente de modo demo con teléfonos de emprendedores, órdenes del mes actual en horario Argentina con sus items y créditos de ledger, y cuotas mensuales cobradas para poblar el Dashboard en modo `demo`.

## Impact

- **Frontend (`/frontend/src`):** Modifica `api/client.js`, `context/StoreStatusContext.jsx`, `pages/Login.jsx`, `App.jsx`; agrega `api/adminApi.js`, `context/AuthContext.jsx`, `components/PublicLayout.jsx`, `components/admin/*`, `pages/admin/AdminDashboard.jsx`, `pages/admin/AdminPlaceholder.jsx`. Sin nuevas dependencias npm.
- **Backend (`/backend`):** Modifica `MerchantFeeStatusResponse.java`, `MerchantFeeService.java`, `DemoDataSeeder.java` y tests de integración (`AdminMerchantFeesIntegrationTest.java`, `DemoModeIntegrationTest.java`). Sin migraciones Flyway nuevas ni breaking changes en API.
