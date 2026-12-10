# Tasks

## 1. Backend: Flyway V6 y Perfil Público de Emprendedores

- [x] 1.1 Crear `backend/src/main/resources/db/migration/V6__add_merchant_public_profile_fields.sql` agregando `public_bio TEXT`, `cover_image_url TEXT`, `location VARCHAR(120)` e `instagram_handle VARCHAR(100)` en `merchants`, y mapear los campos en `Merchant.java`; verificar que el contexto arranca con `hibernate.ddl-auto=validate`.
- [x] 1.2 Actualizar `PublicMerchantResponse` y `PublicCatalogService.listPublicMerchants` para exponer `publicBio`, `coverImageUrl`, `location` e `instagramHandle` (sin exponer `notes`, `contactPhone` ni `contactEmail`).
- [x] 1.3 Agregar/actualizar test de integración con Testcontainers (`postgres:16-alpine`) verificando la migración `V6` y la exposición de los campos públicos (y exclusión de datos privados) en `GET /api/v1/public/catalog/merchants`, ejecutando `./gradlew test --tests "*PublicCatalog*"`.

## 2. Backend: Modo Demo Opcional (`DemoDataSeeder`, `DemoPaymentGatewayAdapter` y Simulador)

- [x] 2.1 Configurar propiedades `app.demo.enabled` (default `false`) y `app.mercadopago.mode` (default `live`) en `application.yaml`, crear `application-demo.yaml` activando ambos en modo demo, y anotar `MercadoPagoRestClientAdapter` con `@ConditionalOnProperty(prefix = "app.mercadopago", name = "mode", havingValue = "live", matchIfMissing = true)`.
- [x] 2.2 Implementar `DemoDataSeeder` (`ApplicationRunner` con `@Order(2)` bajo `app.demo.enabled=true`) cargando de forma idempotente categorías activas, emprendedores con perfil público completo, productos activos con `image_status = APPROVED` (incluyendo al menos uno con `stockAvailable = 0` y uno con `stockAvailable = 1`) y zonas de envío por código postal; verificar idempotencia ejecutando el seeder dos veces en test de integración.
- [x] 2.3 Implementar `DemoPaymentGatewayAdapter` (`PaymentGatewayPort` bajo `app.mercadopago.mode=demo`) devolviendo `checkoutUrl = {frontendBaseUrl}/checkout/return?orderNumber={orderNumber}&token={token}&demo=true`, y `DemoPaymentController` + servicio transaccional (`POST /api/v1/public/demo/orders/{orderNumber}/simulate-payment?token=...&outcome=approved|rejected`) reutilizando `WebhookOrderTxService` para aprobaciones y liberando stock en rechazos.
- [x] 2.4 Agregar tests de integración con Testcontainers verificando: (a) flujo completo checkout + simulación `approved` y `rejected` cuando `app.mercadopago.mode=demo`, y (b) ausencia del endpoint `/api/v1/public/demo/orders/.../simulate-payment` cuando `app.mercadopago.mode=live`, corriendo `./gradlew test --tests "*Demo*"`.

## 3. Frontend: Infraestructura API, Estado Operativo y Carrito Global

- [x] 3.1 Crear `frontend/.env.example` (`VITE_API_BASE_URL=http://localhost:8080`), `frontend/src/api/client.js` (wrapper `fetch` + `ApiError` con parseo RFC 7807 `ProblemDetail`), `frontend/src/api/publicApi.js` y `frontend/src/utils/formatters.js` (formato moneda ARS y mapeo slug -> ícono Lucide); verificar con `npm run lint`.
- [x] 3.2 Crear `frontend/src/context/StoreStatusContext.jsx` y `frontend/src/components/StoreStatusBanner.jsx` consultando `GET /api/v1/public/store/status` al iniciar y mostrando banner no invasivo cuando `operationalMode === 'POS_OPEN_WEB_PAUSED'`; verificar con `npm run lint`.
- [x] 3.3 Crear `frontend/src/context/CartContext.jsx` (persistido en `localStorage`, validación contra `stockAvailable`, acciones `addItem`, `updateQuantity`, `removeItem`, `clearCart`, estado global `isCartOpen` y `isCheckoutOpen`) y `frontend/src/components/CartDrawer.jsx` (reemplazando el `<aside>` vacío de `Catalog.jsx` manteniendo estética existente); verificar con `npm run lint`.
- [x] 3.4 Integrar `StoreStatusProvider`, `CartProvider`, `StoreStatusBanner`, `CartDrawer` y `CheckoutModal` globalmente en `frontend/src/App.jsx`, conectar `Navbar.jsx` al `CartContext` (`cartCount` y `openCart`) y corregir rutas relativas de assets públicos (`/assets/las-miliuna.png` en `Navbar.jsx`, `/assets/hero-banner.png` en `Hero.jsx`); verificar con `npm run build`.

## 4. Frontend: Pantallas Públicas Conectadas (`Home`, `SearchBar`, `Catalog`, `Entrepreneurs`)

- [x] 4.1 Conectar `SearchBar.jsx` (navegación a `/catalogo?q=...`), `ExploreCategories.jsx` (consumiendo `/public/catalog/categories` y navegando a `/catalogo?categorySlug=...`) y `BestSellersSection.jsx` (consumiendo `/public/catalog/products?size=4&sort=createdAt,desc` y usando `CartContext.addItem`, corrigiendo el `ReferenceError` de `handleAddToCart`); verificar eliminando imports de `data/bestSellers.js` y corriendo `npm run lint`.
- [x] 4.2 Conectar `Catalog.jsx`, `ProductCard.jsx`, `FilterDropdown.jsx` y `SortDropdown.jsx` a `GET /api/v1/public/catalog/products` y `GET /api/v1/public/catalog/merchants` sincronizados con query params de la URL (`categorySlug`, `merchantIds`, `q`, `onlyInStock`, `sort`, `page`), reemplazando "Solo con descuento" por filtros reales (`onlyInStock`, categorías, multi-selección de emprendedores), agregando paginación, precios ARS, badge "Sin stock" + botón deshabilitado cuando `inStock === false` y placeholder visual cuando `imageUrl === null` o falla la carga; verificar con `npm run lint`.
- [x] 4.3 Conectar `Entrepreneurs.jsx` a `GET /api/v1/public/catalog/merchants` usando `brandName`, `publicBio`, `coverImageUrl`, `location` e `instagramHandle` con fallbacks visuales limpios si vienen nulos, manteniendo el efecto flip y enlazando "Ver productos" a `/catalogo?merchantIds={merchantId}` (sin depender de `data/entrepreneurs.js`); verificar con `npm run lint`.

## 5. Frontend: Checkout Real con MercadoPago y Pantalla de Retorno + WhatsApp

- [x] 5.1 Actualizar `CheckoutModal.jsx` al contrato real de `POST /api/v1/public/checkout` (`customerName`, `customerEmail`, `customerPhone`, `fulfillmentType: STORE_PICKUP | SHIPPING`, `shippingAddress`), eliminar `$8` hardcodeado y la opción mock de transferencia 10% off, integrar `GET /api/v1/public/shipping/estimate?zipCode=...` como dato informativo aclarando que el envío se coordina y abona aparte por WhatsApp, deshabilitar confirmación cuando `POS_OPEN_WEB_PAUSED`, y manejar `201` (vaciar carrito + redirigir a `checkoutUrl`), `423 Locked` y `409 Conflict`; verificar con `npm run lint`.
- [x] 5.2 Crear `frontend/src/pages/CheckoutReturn.jsx` y registrarla en `App.jsx` en `/checkout/return` y `/checkout/retorno`, leyendo `orderNumber`, `token` y `demo`, consultando `GET /api/v1/public/orders/{orderNumber}?token=...`, renderizando estados reales (`PENDING_PAYMENT` con botón actualizar + polling acotado, `PAID_PENDING_DISPATCH`, `PAID_STOCK_CONFLICT`, `CANCELLED`, `EXPIRED`, etc.), ítems, totales, botón principal a `whatsappUrl` (`wa.me`) y recuadro discreto de "Modo Demo" cuando `demo=true` y `status === 'PENDING_PAYMENT'`; verificar con `npm run lint`.

## 6. Verificación Integral

- [x] 6.1 Ejecutar suite completa del backend (`./gradlew test`) con Testcontainers verificando que todos los tests pasan sin regresiones.
- [x] 6.2 Ejecutar `npm run lint` y `npm run build` en `/frontend` verificando cero errores de lint y build de producción limpio.
