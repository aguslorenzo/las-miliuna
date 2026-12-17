# Las Miliuna — Plataforma Omnicanal

Monorepo con `/backend` (Java 21 + Spring Boot 4.1 + Flyway + PostgreSQL 16) y `/frontend` (React + Vite + Tailwind CSS), optimizado para **Render Free Tier (512 MB)**, **Supabase PostgreSQL** y **Cloudflare Pages**.

---

## Integración Mercado Pago Checkout Pro (Sandbox y Producción)

### Variables de entorno en Render (`/backend`)

| Variable | Sandbox / Staging | Producción (Live) | Descripción |
| --- | --- | --- | --- |
| `MP_MODE` | `sandbox` | `live` | Selecciona `sandbox_init_point` (`sandbox`), `init_point` (`live`) o simulador (`demo` solo con `SPRING_PROFILES_ACTIVE=demo`). |
| `MP_ACCESS_TOKEN` | `TEST-...` (vendedor de prueba) | `APP_USR-...` (cuenta real) | Access Token privado de Mercado Pago. Validación *fail-fast* al arrancar en `live` y `sandbox`. |
| `MP_WEBHOOK_SECRET` | Secreto de Webhooks de la app de prueba | Secreto de Webhooks productivo | Clave HMAC-SHA256 para validar el header `x-signature`. |
| `MP_WEBHOOK_SIGNATURE_VERIFICATION_ENABLED` | `true` | `true` | Mantiene validación criptográfica fail-closed en `POST /api/v1/public/webhooks/mercadopago`. |
| `MP_SYNC_COOLDOWN_SECONDS` | `8` | `8` | Cooldown mínimo por orden en `POST /api/v1/public/orders/{orderNumber}/sync-payment`. |
| `APP_CHECKOUT_FRONTEND_BASE_URL` | `https://<staging>.pages.dev` | `https://<dominio-prod>` | URL base para `back_urls` (`/checkout/return`). Si apunta a `localhost`, se omite `auto_return` automáticamente. |
| `APP_CHECKOUT_WEBHOOK_BASE_URL` | `https://<api-staging>.onrender.com` | `https://<api-prod>.onrender.com` | URL pública que Mercado Pago invoca en `notification_url`. |
| `APP_CHECKOUT_RESERVATION_TTL_MINUTES` | `15` | `15` | Duración de reserva temporal de stock en `PENDING_PAYMENT`. |
| `APP_CHECKOUT_EXPIRATION_GRACE_SECONDS` | `120` | `120` | Margen de gracia antes de liberar stock de reservas vencidas. |

> **Nota sobre modo `demo` local:** Con `SPRING_PROFILES_ACTIVE=demo` ([application-demo.yaml](backend/src/main/resources/application-demo.yaml)), la validación de credenciales reales se omite automáticamente y se habilita el simulador local de pagos.

### Variables de entorno en Cloudflare Pages (`/frontend`)

El frontend **no requiere ninguna credencial ni clave de Mercado Pago**. Solo configurar:

```env
VITE_API_BASE_URL=https://<tu-backend>.onrender.com
```

### Checklist de validación en Sandbox antes de pasar a Producción

1. **Crear usuarios de prueba en Mercado Pago Developers:** un **Vendedor de prueba** y un **Comprador de prueba** (ambos en Argentina / ARS).
2. **Configurar credenciales y webhook:**
   - Cargar en Render `MP_MODE=sandbox` y `MP_ACCESS_TOKEN` del Vendedor de prueba.
   - Registrar en el panel de MP Developers la URL de webhook `https://<tu-backend>.onrender.com/api/v1/public/webhooks/mercadopago` suscripta al evento **Pagos (`payment`)** y copiar la clave secreta en `MP_WEBHOOK_SECRET`.
3. **Probar flujo completo en ventana incógnito** (iniciando sesión en Mercado Pago con el **Comprador de prueba**):
   - **Aprobado (`APRO`):** verificar redirección a `sandbox_init_point`, retorno a `/checkout/return`, vaciado automático del carrito recién al confirmarse `PAID_PENDING_DISPATCH`, botón prominente de WhatsApp, `stock_reserved = 0`, asiento `SALE_CREDIT` en ledger y metadatos MP visibles en `OrderDetailDrawer`.
   - **Rechazado (`OTHE` / `FUND`) + reintento:** verificar que el primer rechazo queda registrado en `order_payment_events` manteniendo la orden en `PENDING_PAYMENT` y la reserva de stock intacta, y que un segundo intento aprobado liquida la orden normalmente.
   - **Retoma de pago con pieza única (`stockAvailable === 1`):** volver atrás desde Checkout Pro sin pagar, abrir el carrito y usar **"Retomar pago en Mercado Pago"** sin crear una orden duplicada ni chocar con la propia reserva.
   - **Reconciliación activa (anti cold-start):** validar que `POST /api/v1/public/orders/{orderNumber}/sync-payment` y el botón **"Verificar pago en Mercado Pago"** en `/admin/ordenes` confirman el estado real contra la API de MP.
4. **Promover a Producción:** cambiar únicamente `MP_MODE=live`, `MP_ACCESS_TOKEN=APP_USR-...` y `MP_WEBHOOK_SECRET` productivo en Render y redeployar.

---

## Comandos locales

- **Backend tests (Testcontainers PostgreSQL 16):**
  ```bash
  cd backend
  ./gradlew test
  ```
- **Frontend desarrollo / lint / build:**
  ```bash
  cd frontend
  npm run dev
  npm run lint
  npm run build
  ```
