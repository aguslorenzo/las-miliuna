# Proposal

## Why

La tienda pública maquetada en `/frontend` todavía consume datos mockeados en memoria (`src/data/`), tiene el drawer lateral del carrito vacío y no está conectada contra el backend real en `/backend`. Conectar la tienda pública completa —incluyendo estado operativo, catálogo con filtros reales, emprendedores, carrito persistido, checkout con MercadoPago y pantalla de retorno con WhatsApp— junto con un modo `demo` opcional en el backend permite realizar una demo funcional de punta a punta con la dueña del local sin depender todavía del panel de administración (Front Spec 2).

## What Changes

- **Backend — Perfil público de emprendedores (Flyway `V6`):**
  - Nueva migración `V6__add_merchant_public_profile_fields.sql` que agrega columnas opcionales en `merchants` (`public_bio`, `cover_image_url`, `location`, `instagram_handle`).
  - Exposición de esos campos en `PublicMerchantResponse` (`GET /api/v1/public/catalog/merchants`) y soporte en la entidad `Merchant`.
- **Backend — Modo Demo opcional (aislado del modo `live`):**
  - `DemoDataSeeder` activado únicamente con `@Profile("demo")` (o `app.demo.enabled=true`) que carga de forma idempotente categorías, emprendedores con perfil público, productos activos (`image_status = APPROVED`, incluyendo al menos uno sin stock y uno con stock bajo) y zonas de envío.
  - `DemoPaymentGatewayAdapter` (implementando `PaymentGatewayPort`) activo únicamente cuando `app.mercadopago.mode=demo` (default `live` conserva `MercadoPagoRestClientAdapter`), redirigiendo a `/checkout/return?orderNumber=...&token=...&demo=true`.
  - Endpoint `POST /api/v1/public/demo/orders/{orderNumber}/simulate-payment` activo exclusivamente en modo `demo` para aprobar o rechazar una orden `PENDING_PAYMENT` ejecutando el flujo real de confirmación/cancelación y liberación o descuento de stock.
- **Frontend — Infraestructura API, Estado Operativo y Carrito Global:**
  - Cliente HTTP centralizado (`frontend/src/api/`) con `VITE_API_BASE_URL` (fallback `http://localhost:8080`) y parseo uniforme de errores `ProblemDetail` (RFC 7807) en español.
  - `StoreStatusContext` consultando `GET /api/v1/public/store/status` al iniciar; muestra banner no invasivo y deshabilita checkout cuando `operationalMode === 'POS_OPEN_WEB_PAUSED'`.
  - `CartContext` global persistido en `localStorage`, validando cantidades contra `stockAvailable`, elevando el drawer lateral del carrito (hoy vacío en `Catalog.jsx`) y el `CheckoutModal` a nivel global.
  - Corrección de rutas relativas de assets públicos (`/assets/las-miliuna.png`, `/assets/hero-banner.png`) para que funcionen en rutas anidadas.
- **Frontend — Pantallas Públicas Conectadas, Checkout y Retorno:**
  - `Home` (`ExploreCategories`, `BestSellersSection`, `SearchBar`), `Catalog` (`ProductCard`, `FilterDropdown`, `SortDropdown`, paginación, sincronización con query params), y `Entrepreneurs` conectados al backend real respetando 100% la estética y JSX existentes.
  - `CheckoutModal` alineado al contrato real de `POST /api/v1/public/checkout` (MercadoPago cobra únicamente subtotal de productos; `GET /api/v1/public/shipping/estimate` se muestra como dato informativo coordinado aparte por WhatsApp; manejo explícito de `201`, `423 Locked` y `409 Conflict`).
  - Nueva pantalla `CheckoutReturn` montada en `/checkout/return` y `/checkout/retorno`, mostrando estado real de la orden (`GET /api/v1/public/orders/{orderNumber}?token=...`), ítems, totales, botón principal de WhatsApp (`whatsappUrl`) y recuadro discreto de "Modo Demo" cuando `?demo=true` y `status === 'PENDING_PAYMENT'`.

**Fuera de alcance:** Panel de administración (`/admin/**`, Front Spec 2), migración a TypeScript y rediseño visual de componentes ya maquetados.

## Capabilities

### New Capabilities
- `demo-environment-and-payment-simulator`: Seeder idempotente de catálogo/zonas de envío para demo local, pasarela de pago simulada bajo `app.mercadopago.mode=demo` y endpoint exclusivo de simulación de pago (ausente en modo `live`).
- `public-storefront-web`: Cliente API con parseo `ProblemDetail`, estado operativo de tienda (`StoreStatusContext`), y conexión real de las pantallas públicas (`Home`, `SearchBar`, `Catalog`, `Entrepreneurs`) preservando la estética existente.
- `public-cart-checkout-and-return-web`: Carrito global persistido (`CartContext` + drawer lateral), modal de checkout conectado a MercadoPago y estimador informativo de envío, y pantalla de retorno (`/checkout/return` y `/checkout/retorno`) con seguimiento de estado y CTA de WhatsApp.

### Modified Capabilities
- `core-database-schema`: Evolución de esquema `V6__add_merchant_public_profile_fields.sql` agregando columnas de perfil público en `merchants`.
- `public-catalog-browsing`: Extensión de `PublicMerchantResponse` en `GET /api/v1/public/catalog/merchants` para exponer `publicBio`, `coverImageUrl`, `location` e `instagramHandle`.

## Impact

- **Backend (`/backend`):**
  - Nueva migración Flyway `V6__add_merchant_public_profile_fields.sql`.
  - Entidad `Merchant`, DTO `PublicMerchantResponse` y servicio `PublicCatalogService`.
  - Nuevas clases bajo `com.miliuna.api.demo` (o `common/seed` + `order/gateway`) condicionadas por propiedades/perfil (`app.mercadopago.mode`, `app.demo.enabled`).
  - Tests de integración con Testcontainers (`postgres:16-alpine`) verificando `V6`, exposición de campos públicos y ausencia del endpoint demo en modo `live`.
- **Frontend (`/frontend`):**
  - Nuevos módulos en `frontend/src/api/`, `frontend/src/context/`, `frontend/src/components/CartDrawer.jsx`, `frontend/src/pages/CheckoutReturn.jsx` y `frontend/.env.example`.
  - Actualización de `App.jsx`, `Navbar.jsx`, `Hero.jsx`, `SearchBar.jsx`, `ExploreCategories.jsx`, `BestSellersSection.jsx`, `Catalog.jsx`, `ProductCard.jsx`, `FilterDropdown.jsx`, `SortDropdown.jsx`, `Entrepreneurs.jsx`, `CheckoutModal.jsx`.
  - Eliminación del uso de mocks en `frontend/src/data/bestSellers.js` y `frontend/src/data/entrepreneurs.js`.
