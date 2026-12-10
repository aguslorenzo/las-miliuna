# Design

## Context

See [proposal.md](proposal.md) for motivation and scope.

Actualmente:
- **Backend (`/backend`):** Java 21, Spring Boot 4.1.x, PostgreSQL 16 + Flyway (`V1` a `V5`), `hibernate.ddl-auto=validate`, `open-in-view=false`. Todos los endpoints públicos requeridos ya existen (`/api/v1/public/store/status`, `/api/v1/public/catalog/**`, `/api/v1/public/shipping/estimate`, `/api/v1/public/checkout`, `/api/v1/public/orders/{orderNumber}`), CORS ya permite `http://localhost:5173`, pero `DataSeeder` solo crea tienda + usuario admin, `PublicMerchantResponse` solo devuelve `{ merchantId, brandName, skuPrefix }`, y `MercadoPagoRestClientAdapter` es el único bean que implementa `PaymentGatewayPort`.
- **Frontend (`/frontend`):** React 19, Vite 8, Tailwind CSS v4, React Router 7, `lucide-react`, JavaScript/JSX (sin TypeScript). La maquetación visual ya existe en `Home`, `Catalog`, `Entrepreneurs`, `About`, `Navbar`, `ProductCard`, `CheckoutModal`, pero consume mocks en `src/data/` y tiene el estado del carrito confinado en `Catalog.jsx` con el drawer `<aside>` vacío.

## Goals / Non-Goals

**Goals:**
- Preservar al 100% la estética, paleta (`primary-*`, `secondary-purple-*`, `neutral-*`) y estructura JSX de las páginas existentes.
- Mantener estricto aislamiento del modo `demo` en el backend: en configuración por defecto (`app.mercadopago.mode=live`, `app.demo.enabled=false`) no se cargan datos demo ni se registra el controlador de simulación de pagos.
- Garantizar contratos exactos entre frontend y backend sin duplicar lógica de negocio (precios, totales, stock y WhatsApp provienen siempre del backend).

**Non-Goals:**
- Panel de administración (`/admin/**`, Front Spec 2) y pantallas de login funcional.
- Migración a TypeScript o cambios de sistema de diseño / librerías de estado externas (Redux/Zustand no son necesarios; React Context es suficiente).
- Almacenamiento de imágenes / upload de archivos (se utilizan URLs públicas en `cover_image_url` e `image_url`).

## Decisions

### 1. Flyway `V6` y Campos de Perfil Público en `merchants`
- **Decisión:** Crear `V6__add_merchant_public_profile_fields.sql` agregando `public_bio TEXT`, `cover_image_url TEXT`, `location VARCHAR(120)` e `instagram_handle VARCHAR(100)` como columnas nullable en `merchants`. Mapearlas en `Merchant.java` y exponerlas en `PublicMerchantResponse`.
- **Por qué:** Permite que las tarjetas flip de `Entrepreneurs.jsx` muestren datos reales del backend en esta demo y deja el modelo listo para ser editado desde el panel admin en Front Spec 2 sin tocar la columna interna `notes`.
- **Alternativa descartada:** Resolverlo solo en frontend con texto/fotos derivadas de productos. Se descartó porque deja incompleta la ficha editorial del emprendedor (bio, Instagram, localidad).

### 2. Aislamiento del Modo Demo en Backend (`@ConditionalOnProperty` + perfil `demo`)
- **Decisión:**
  - Agregar propiedades en `application.yaml`:
    - `app.demo.enabled: ${APP_DEMO_ENABLED:false}`
    - `app.mercadopago.mode: ${MP_MODE:live}`
  - Crear `application-demo.yaml` que activa `app.demo.enabled: true` y `app.mercadopago.mode: demo` (para levantar localmente con `--spring.profiles.active=demo` o variables de entorno).
  - Anotar `MercadoPagoRestClientAdapter` con `@ConditionalOnProperty(prefix = "app.mercadopago", name = "mode", havingValue = "live", matchIfMissing = true)`.
  - Crear `DemoPaymentGatewayAdapter implements PaymentGatewayPort` anotado con `@ConditionalOnProperty(prefix = "app.mercadopago", name = "mode", havingValue = "demo")`, devolviendo `checkoutUrl = {frontendBaseUrl}/checkout/return?orderNumber={orderNumber}&token={token}&demo=true`.
  - Crear `DemoPaymentController` (`POST /api/v1/public/demo/orders/{orderNumber}/simulate-payment`) anotado con `@ConditionalOnProperty(prefix = "app.mercadopago", name = "mode", havingValue = "demo")`. Reutiliza `WebhookOrderTxService` (para `approved`, pasando la orden a `PAID_PENDING_DISPATCH` / `PAID_STOCK_CONFLICT` y registrando asientos en ledger) y la lógica de cancelación/liberación de stock (para `rejected`), retornando `PublicOrderStatusResponse` actualizado.
  - Crear `DemoDataSeeder` (`ApplicationRunner`, `@Order(2)` para correr después de `DataSeeder`) anotado con `@ConditionalOnProperty(prefix = "app.demo", name = "enabled", havingValue = "true")`.
- **Por qué:** Cero riesgo en producción (`live` es el default si la propiedad se omite), el controlador demo directamente no se registra en el contexto de Spring en modo `live`, y el simulador ejercita el flujo transaccional real de órdenes, stock y ledger.
- **Alternativa descartada:** Simular el pago solo en frontend con estado mock. Se descartó porque no reflejaría la orden real en `GET /api/v1/public/orders/{orderNumber}`, ni el descuento de stock ni el link real de `wa.me`.

### 3. Arquitectura Frontend (`api/`, `context/`, `utils/`)
```text
App.jsx
  +-- StoreStatusProvider  (GET /api/v1/public/store/status -> operationalMode, refreshStatus)
        +-- CartProvider   (localStorage "miliuna_cart_v1", stock cap, isCartOpen, isCheckoutOpen)
              +-- BrowserRouter
                    +-- StoreStatusBanner (solo visible si POS_OPEN_WEB_PAUSED)
                    +-- Routes: /, /catalogo, /emprendedores, /nosotras, /login,
                    |           /checkout/return, /checkout/retorno
                    +-- CartDrawer        (global, accesible desde cualquier pagina)
                    +-- CheckoutModal     (global, consume CartContext + StoreStatusContext)
```
- **Cliente API (`frontend/src/api/client.js`):** Wrapper sobre `fetch` usando `import.meta.env.VITE_API_BASE_URL || "http://localhost:8080"`. Parsea respuestas no-2xx intentando leer JSON RFC 7807 (`title`, `detail`, `status`, `errorCode`, `errors`) y lanza una clase `ApiError`.
- **Servicios (`frontend/src/api/publicApi.js`):** Funciones limpias por dominio (`getStoreStatus`, `getPublicCategories`, `getPublicMerchants`, `getPublicProducts`, `getPublicProduct`, `estimateShipping`, `createCheckout`, `getPublicOrder`, `simulateDemoPayment`).
- **Utilidades (`frontend/src/utils/formatters.js`):** Formateo de moneda ARS (`Intl.NumberFormat("es-AR", ...)`) y mapeo de `categorySlug` -> ícono `lucide-react` con fallback `Sparkles`.
- **Rutas de retorno:** Montar `CheckoutReturn` tanto en `/checkout/return` (la ruta que genera `MercadoPagoRestClientAdapter.buildReturnUrl`) como en `/checkout/retorno`.
- **Assets públicos:** Corregir `src="assets/..."` a `src="/assets/..."` en `Navbar.jsx` y `Hero.jsx` para evitar imágenes rotas en rutas con múltiples segmentos.

### 4. Flujo de Checkout y Manejo de Errores
- **Paso 1 (Datos y Entrega):** `nombre` + `apellido` se combinan en `customerName`; `isPickup` mapea a `fulfillmentType: "STORE_PICKUP"` vs `"SHIPPING"`. Al ingresar código postal con `SHIPPING`, se dispara `GET /api/v1/public/shipping/estimate?zipCode=...` (con debounce ~400ms) y se muestra el resultado como **costo estimado informativo** ("Se coordina y abona aparte con Mili por WhatsApp"), **nunca sumado** al total a pagar en MercadoPago.
- **Paso 2 (Resumen de Pago):** Elimina la opción mock de transferencia con 10% de descuento y presenta claramente MercadoPago como único medio online (cobrando solo el subtotal de productos).
- **Paso 3 (Confirmar):** Invoca `POST /api/v1/public/checkout`:
  - `201 Created`: vacía el carrito (`clearCart()`) y ejecuta `window.location.assign(res.checkoutUrl)`.
  - `423 Locked`: dispara `refreshStatus()` en `StoreStatusContext` y muestra banner de pausa por apertura física dentro del modal.
  - `409 Conflict`: muestra `error.detail` en español, mantiene el carrito para que el usuario ajuste cantidades y refresca el catálogo / stock si está visible.

### 5. Retorno de Checkout y Polling Acotado
- `CheckoutReturn` lee `orderNumber`, `token` y `demo` de `useSearchParams()`.
- Si `status === "PENDING_PAYMENT"` y `demo !== "true"`, realiza polling liviano cada 4 segundos hasta un máximo de 10 intentos (o botón manual "Actualizar estado") para capturar la llegada del webhook real de MercadoPago sin sobrecargar el servidor.
- Muestra estados diferenciados (`PENDING_PAYMENT`, `PAID_PENDING_DISPATCH`, `PAID_STOCK_CONFLICT`, `CANCELLED`, `EXPIRED`, `READY_FOR_PICKUP`, `SHIPPED`, `COMPLETED`), detalle de ítems, totales, y botón principal `whatsappUrl` (`target="_blank" rel="noopener noreferrer"`).

## Risks / Trade-offs

- **[Risk] WebhookOrderTxService acoplado a datos de pago de MP al simular en modo demo** → En `DemoPaymentController`, usar el mismo servicio transaccional (`WebhookOrderTxService`) pasándole un `PaymentInfoResult` sintético (`paymentId = "DEMO-PAY-" + orderNumber`, `status = "approved"`, `transactionAmount = order.getTotalAmount()`, `currencyId = "ARS"`). Para `rejected`, ejecutar una transición transaccional dedicada que cancele `PENDING_PAYMENT` y restaure `stockAvailable`/`stockReserved`.
- **[Risk] `CartContext` en `localStorage` con datos de stock desactualizados** → Al agregar/incrementar se valida contra `stockAvailable` conocido en el cliente, y el backend sigue siendo la fuente de verdad atómica (`409 Conflict` con feedback claro si el stock cambió entre sesiones).
- **[Risk] Imágenes externas de Unsplash en `DemoDataSeeder` sin conexión a internet** → El frontend incluye fallback visual (`onError` + `imageUrl === null`) en `ProductCard` y `Entrepreneurs` para que nunca se vean íconos de imagen rota incluso offline.

## Migration Plan

1. Ejecutar migración Flyway `V6__add_merchant_public_profile_fields.sql` (aditiva, 100% retrocompatible con filas existentes en `merchants`).
2. Desplegar backend con `app.mercadopago.mode=live` y `app.demo.enabled=false` (defaults seguros).
3. Para demostraciones locales con Milagros, levantar backend con `--spring.profiles.active=demo` y frontend con `npm run dev` (consumiendo `http://localhost:8080`).
4. Rollback: no destructivo (las columnas en `V6` son nullable y opcionales; el frontend opera contra endpoints públicos ya existentes).
