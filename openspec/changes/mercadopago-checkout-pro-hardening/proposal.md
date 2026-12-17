# Proposal

## Why

La integración base de Mercado Pago Checkout Pro en Las Miliuna ya tiene checkout en 3 fases, reserva TTL y receptor de webhooks, pero presenta brechas críticas para operar con pagos reales en Sandbox y Producción sobre Render Free Tier (512 MB), Supabase PostgreSQL y Cloudflare Pages: un rechazo de tarjeta cancela prematuramente la orden impidiendo reintentos en Checkout Pro, los medios offline (Rapipago/Pago Fácil) generan conflictos inevitables con la reserva de 15 minutos, no hay reconciliación activa ante cold starts o demoras de webhooks, el carrito se vacía antes de pagar y el panel admin no muestra los datos de auditoría del pago de Mercado Pago.

## What Changes

- **Checkout Pro real (Sandbox y Producción) y resguardo de arranque:**
  - Soporte explícito de `app.mercadopago.mode` (`live`, `sandbox`, `demo`) en `MercadoPagoProperties`, eligiendo `sandbox_init_point` en `sandbox` e `init_point` en `live`.
  - Enriquecimiento de la preferencia de Checkout Pro: exclusión de medios offline (`ticket`, `atm`), envío de `payer` y `statement_descriptor`, `auto_return` condicional (omitido en `localhost` para evitar HTTP 400), y persistencia de `mp_checkout_url` en `orders`.
  - Validación *fail-fast* al arrancar en `live` (y contra placeholders inválidos en `sandbox`) sin afectar jamás el perfil `demo` ni los tests automatizados.
  - Consolidación de `OrderPricingService` como punto único de cálculo de ítems, subtotal, descuento y total final para desacoplar la lógica de pagos de un futuro spec de descuentos.
- **Resiliencia de webhooks, auditoría de pagos y reconciliación activa:**
  - Normalización a minúsculas de `data.id` en la firma HMAC-SHA256 (`x-signature`).
  - Nueva migración Flyway `V8` agregando columnas de detalle de pago MP en `orders` (`mp_checkout_url`, `mp_payment_status`, `mp_payment_status_detail`, `mp_payment_method_id`, `mp_payment_type_id`) y tabla append-only `order_payment_events` para auditoría de intentos y eventos.
  - **Cambio de comportamiento ante pagos rechazados (`rejected`):** registrar el intento en `order_payment_events` y actualizar el detalle en `orders`, pero **mantener la orden en `PENDING_PAYMENT` hasta que venza el TTL de 15 minutos** para que el comprador pueda reintentar con otra tarjeta en Checkout Pro sin perder su reserva.
  - Nuevos endpoints de reconciliación activa server-to-server contra Mercado Pago: `POST /api/v1/public/orders/{orderNumber}/sync-payment?token=...` (con *short-circuit* para órdenes ya resueltas y cooldown mínimo por orden de 8 segundos) y `POST /api/v1/admin/orders/{orderId}/sync-payment`.
- **Evolución de UX en tienda pública y panel admin:**
  - Diferir el vaciado del carrito en `CheckoutModal.jsx` hasta confirmar pago en `CheckoutReturn.jsx`, persistiendo en `localStorage` la orden `PENDING_PAYMENT` activa (`orderNumber`, `publicAccessToken`, `checkoutUrl`, `expiresAt`) para ofrecer acceso directo a **"Retomar pago en Mercado Pago"** desde `CartDrawer.jsx` / `CheckoutModal.jsx` y evitar colisiones de stock con piezas únicas (`stockAvailable === 1`).
  - Invocar reconciliación activa en `CheckoutReturn.jsx` al volver de MP, ofrecer CTA "Continuar pago en Mercado Pago" mientras siga `PENDING_PAYMENT`, y mostrar el botón prominente de WhatsApp recién cuando el pago esté confirmado (discreto/secundario mientras esté `PENDING_PAYMENT`).
  - Mostrar metadatos de pago de Mercado Pago y botón "Verificar pago en Mercado Pago" en `OrderDetailDrawer.jsx`.

## Capabilities

### New Capabilities
<!-- Ninguna capacidad raíz nueva; el cambio endurece y extiende las 4 capacidades existentes de checkout, webhooks, storefront y admin orders. -->

### Modified Capabilities
- `ecommerce-checkout-and-ttl-reservation`: Configuración explícita `sandbox`/`live` en `RestClient`, exclusión de medios offline (`ticket`/`atm`), `payer`/`statement_descriptor`, `auto_return` condicional, persistencia de `mp_checkout_url`, cálculo centralizado en `OrderPricingService` y validación *fail-fast* de credenciales al arrancar (aislada de `demo` y tests).
- `mercadopago-webhook-and-ledger-settlement`: Normalización de `data.id` en firma HMAC, auditoría en `order_payment_events` y columnas MP en `orders`, mantenimiento de `PENDING_PAYMENT` ante `rejected` hasta vencimiento de TTL, y reconciliación activa server-to-server (pública con *short-circuit* + cooldown, y admin).
- `public-cart-checkout-and-return-web`: Vaciado diferido del carrito hasta confirmación de pago, persistencia de orden pendiente activa con botón "Retomar pago en Mercado Pago" para piezas únicas, sincronización activa en retorno, y jerarquía visual del CTA de WhatsApp según estado de pago.
- `admin-orders-web`: Visualización de metadatos de pago de Mercado Pago (`mpPreferenceId`, `mpPaymentId`, `mpPaymentStatus`, `mpPaymentStatusDetail`, medio/tipo de pago) y acción operativa "Verificar pago en Mercado Pago" en `OrderDetailDrawer`.

## Impact

- **Backend (`/backend`):** Migración Flyway `V8`, entidades `Order` y nueva `OrderPaymentEvent` + repositorio, `MercadoPagoProperties`, nuevo validador de arranque condicional, `OrderPricingService`, `CheckoutTxService`, `MercadoPagoRestClientAdapter`, `MercadoPagoSignatureValidator`, `MercadoPagoWebhookService`, `WebhookOrderTxService`, nuevo servicio de reconciliación activa (`MercadoPagoSyncService`), `PublicOrderController`, `AdminOrderController`, DTOs públicos/admin y suite de tests unitarios + integración (Testcontainers).
- **Frontend (`/frontend`):** `CartContext.jsx`, `CartDrawer.jsx`, `CheckoutModal.jsx`, `CheckoutReturn.jsx`, `OrderDetailDrawer.jsx`, `publicApi.js`, `adminApi.js`.
- **Infraestructura / Config:** Variables de entorno documentadas para Render (`MP_MODE`, `MP_ACCESS_TOKEN`, `MP_WEBHOOK_SECRET`, `APP_CHECKOUT_FRONTEND_BASE_URL`, `APP_CHECKOUT_WEBHOOK_BASE_URL`) sin secretos nuevos en Cloudflare Pages ni dependencias externas adicionales en Gradle.
