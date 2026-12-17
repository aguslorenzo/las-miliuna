# Tasks

## 1. Esquema de Base de Datos y Entidades de Auditoría (Flyway V8)

- [x] 1.1 Crear la migración `backend/src/main/resources/db/migration/V8__add_mp_payment_audit_and_checkout_url.sql` agregando `mp_checkout_url`, `mp_payment_status`, `mp_payment_status_detail`, `mp_payment_method_id` y `mp_payment_type_id` en `orders`, más la tabla append-only `order_payment_events` con sus índices; verificar que `Hibernate ddl-auto=validate` y Flyway migran sin errores en `SchemaConstraintsAndConcurrencyIntegrationTest`.
- [x] 1.2 Actualizar la entidad `Order`, crear `PaymentEventSource`, `OrderPaymentEvent` y `OrderPaymentEventRepository`, y verificar el mapeo JPA compilando y ejecutando `./gradlew test --tests "*SchemaConstraintsAndConcurrencyIntegrationTest"`.

## 2. Configuración Mercado Pago, Validación Fail-Fast y Punto Único de Pricing

- [x] 2.1 Extender `MercadoPagoProperties` y `application.yaml` con `mode` (`live`/`sandbox`/`demo`), `startup-validation-enabled` (default `true`, `false` en tests y `application-demo.yaml`) y `sync-cooldown-seconds` (`8`); implementar `MercadoPagoStartupValidator` con validación *fail-fast* para `live` y `sandbox` sin afectar `demo` ni tests, y verificar con tests unitarios cubriendo `live` inválido, `sandbox` placeholder, `demo` permitido y validación deshabilitada.
- [x] 2.2 Consolidar `OrderPricingService` para retornar un resultado único (`items`, `subtotalAmount`, `discountAmount`, `totalAmount`, `preferenceItems`) y refactorizar `CheckoutTxService` para consumirlo sin calcular totales por fuera; verificar que los tests existentes de checkout y POS sigan pasando (`./gradlew test --tests "*EcommerceCheckoutIntegrationTest" --tests "*PosProductAndSaleIntegrationTest"`).

## 3. Adaptador Checkout Pro Real (Sandbox/Live) y Persistencia de `mp_checkout_url`

- [x] 3.1 Actualizar `CreatePreferenceCommand`, `PaymentInfoResult`, `PaymentGatewayPort` (agregando `findLatestPaymentByExternalReference`), `MercadoPagoRestClientAdapter` y `DemoPaymentGatewayAdapter` para: seleccionar `sandbox_init_point` en `sandbox` e `init_point` en `live`, enviar `payer`, `statement_descriptor: "LAS MILIUNA"`, excluir medios offline (`ticket`, `atm`), omitir `auto_return` en URLs `localhost`/`127.0.0.1`, y mapear `status_detail`, `payment_method_id` y `payment_type_id` en `getPaymentInfo` y `/v1/payments/search`; verificar con `MercadoPagoRestClientAdapterTest` cubriendo todos los casos.
- [x] 3.2 Persistir `mp_checkout_url` junto a `mp_preference_id` en `CheckoutTxService` / `PublicCheckoutService` y exponer `checkoutUrl` (solo cuando `status == PENDING_PAYMENT` y no venció) y metadatos MP en `PublicOrderStatusResponse` y `AdminOrderDetailResponse`; verificar con `EcommerceCheckoutIntegrationTest` y `OrderExpirationAndPublicStatusIntegrationTest`.

## 4. Webhook Resiliente, Auditoría de Intentos y Reconciliación Activa (`sync-payment`)

- [x] 4.1 Normalizar `dataId.trim().toLowerCase(Locale.ROOT)` en `MercadoPagoSignatureValidator` y actualizar `WebhookOrderTxService` para: registrar cada evento verificado en `order_payment_events`, persistir los metadatos MP en `orders`, **mantener `PENDING_PAYMENT` y el stock reservado ante pagos `rejected`/`pending`/`in_process`** (permitiendo reintento con otra tarjeta hasta TTL) y liberar stock solo ante `cancelled`; actualizar y verificar `MercadoPagoSignatureValidatorTest` y `MercadoPagoWebhookAndLedgerIntegrationTest` (incluyendo escenario rechazo + segundo intento aprobado).
- [x] 4.2 Implementar `MercadoPagoSyncService` y los endpoints `POST /api/v1/public/orders/{orderNumber}/sync-payment` (con *short-circuit* para estados pagados/`CANCELLED` y cooldown de 8s por orden) y `POST /api/v1/admin/orders/{orderId}/sync-payment`; verificar con tests de integración en Testcontainers cubriendo confirmación por sync activo sin webhook, *short-circuit*, cooldown y sync desde admin.

## 5. Evolución del Frontend Público (`/frontend`)

- [x] 5.1 Actualizar `frontend/src/api/publicApi.js` agregando `syncPublicOrderPayment(orderNumber, token, paymentId)` y extender `CartContext.jsx` con estado persistido `pendingOrder` en `localStorage` (`orderNumber`, `publicAccessToken`, `checkoutUrl`, `reservationExpiresAt`) con descarte automático al expirar; verificar con `npm run build` y prueba manual en navegador.
- [x] 5.2 Actualizar `CheckoutModal.jsx` y `CartDrawer.jsx` para NO vaciar el carrito al crear el checkout, guardar `pendingOrder` antes de redirigir a `checkoutUrl` y mostrar el acceso directo **"Retomar pago en Mercado Pago"** mientras la reserva siga vigente (evitando colisión con la propia reserva en piezas únicas `stockAvailable === 1`); verificar el flujo completo de ida y vuelta sin pérdida de carrito.
- [x] 5.3 Actualizar `CheckoutReturn.jsx` para invocar `syncPublicOrderPayment` al volver en estado `PENDING_PAYMENT` (pasando `payment_id`/`collection_id` si vino en query params, sin confiar en `status`), vaciar carrito y limpiar `pendingOrder` recién al confirmarse estado pagado, ofrecer botón **"Continuar pago en Mercado Pago"** mientras esté `PENDING_PAYMENT` vigente, y mostrar WhatsApp como CTA principal solo cuando el pago esté confirmado (secundario/discreto en `PENDING_PAYMENT`); verificar modos live/sandbox y demo.

## 6. Visibilidad y Sincronización en Panel Admin (`/frontend`)

- [x] 6.1 Agregar `syncAdminOrderPayment(orderId)` en `frontend/src/api/adminApi.js` y actualizar `OrderDetailDrawer.jsx` para mostrar en "Pago y Entrega" los metadatos de Mercado Pago (`mpPaymentId`, `mpPreferenceId`, `mpPaymentStatus`, `mpPaymentStatusDetail`, medio/tipo de pago) y el botón operativo **"Verificar pago en Mercado Pago"** para órdenes `WEB` en `PENDING_PAYMENT` o `EXPIRED`; verificar refresco de detalle y tabla tras sincronizar.

## 7. Verificación Integral y Documentación de Sandbox/Producción

- [x] 7.1 Ejecutar la suite completa del backend (`./gradlew test`) y el build/lint del frontend (`npm run build` y `npm run lint` si está configurado) verificando cero regresiones en perfiles `live`, `sandbox` y `demo`.
- [x] 7.2 Documentar en `README.md` (o sección de despliegue) las variables de entorno exactas para Render (`MP_MODE`, `MP_ACCESS_TOKEN`, `MP_WEBHOOK_SECRET`, `APP_CHECKOUT_FRONTEND_BASE_URL`, `APP_CHECKOUT_WEBHOOK_BASE_URL`) y Cloudflare Pages, junto al checklist de validación con usuarios de prueba de Mercado Pago Sandbox.
