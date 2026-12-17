# Spec Delta

## MODIFIED Requirements

### Requirement: Non-Transactional MercadoPago Preference Creation and Automatic Compensation
El sistema MUST invocar a la API REST de MercadoPago (`RestClient` con timeouts explícitos) fuera de toda transacción de base de datos tras confirmar la reserva inicial, enviando ítems desde el servicio de pricing, `payer`, `statement_descriptor`, exclusión de medios offline (`ticket` y `atm`), `back_urls`, `notification_url`, expiración alineada al TTL y `auto_return: "approved"` solo si la URL de retorno no es local (`localhost`/`127.0.0.1`). En `sandbox` MUST usar `sandbox_init_point` y en `live` `init_point`, persistiendo `mp_preference_id` y `mp_checkout_url` en una segunda transacción o compensando stock a `CANCELLED` si falla.

#### Scenario: Creacion exitosa de preferencia MercadoPago y retorno de URL y token
- **WHEN** la reserva inicial se confirma y MercadoPago responde exitosamente con `preferenceId` e `initPoint` en modo `live`
- **THEN** el payload enviado incluye `payer`, `statement_descriptor` y `payment_methods.excluded_payment_types` (`ticket`, `atm`), el sistema guarda `mp_preference_id` y `mp_checkout_url` en la orden y responde `HTTP 201 Created` con `{ orderId, orderNumber, publicAccessToken, checkoutUrl, reservationExpiresAt, subtotalAmount, totalAmount, shippingEstimateAmount }`

#### Scenario: Creacion exitosa de preferencia en modo sandbox selecciona sandbox_init_point
- **WHEN** `app.mercadopago.mode=sandbox`, la reserva inicial se confirma y MercadoPago responde con `id`, `init_point` y `sandbox_init_point`
- **THEN** el sistema persiste `mp_preference_id` y `mp_checkout_url = sandbox_init_point` respondiendo `HTTP 201 Created` con esa URL

#### Scenario: Creacion de preferencia con frontend local omite auto_return para evitar HTTP 400
- **WHEN** `app.checkout.frontend-base-url` apunta a `http://localhost:5173`
- **THEN** la solicitud a `POST /checkout/preferences` incluye `back_urls` pero omite el campo `auto_return`

#### Scenario: Compensacion automatica de stock si falla o da timeout la API de MercadoPago
- **WHEN** la reserva inicial movió 1 unidad a `stock_reserved` pero la llamada HTTP a MercadoPago lanza error o timeout
- **THEN** el sistema revierte `stock_reserved` de vuelta a `stock_available`, actualiza la orden a `CANCELLED` y devuelve un error `ProblemDetail` en español al cliente sin dejar stock bloqueado

## ADDED Requirements

### Requirement: Fail-Fast MercadoPago Credentials Validation on Startup
Cuando la validación de arranque esté habilitada, el sistema MUST fallar al iniciar si `mode=live` tiene credenciales vacías, placeholder o prefijo `TEST-`, o si `mode=sandbox` tiene `access-token` vacío o placeholder. Esta validación MUST omitirse en perfil `demo` (`mode=demo`) y cuando se deshabilite en tests.

#### Scenario: Arranque bloqueado en modo live con token TEST o placeholder
- **WHEN** la aplicación intenta arrancar con `app.mercadopago.mode=live`, validación habilitada y `MP_ACCESS_TOKEN=TEST-00000000-0000-0000-0000-000000000000` (o `MP_WEBHOOK_SECRET` default local)
- **THEN** el arranque falla inmediatamente con un mensaje claro indicando qué variable de entorno de MercadoPago es inválida

#### Scenario: Arranque bloqueado en modo sandbox con placeholder por defecto
- **WHEN** la aplicación intenta arrancar con `app.mercadopago.mode=sandbox`, validación habilitada y `MP_ACCESS_TOKEN=TEST-00000000-0000-0000-0000-000000000000`
- **THEN** el arranque falla inmediatamente exigiendo un token de vendedor de prueba real

#### Scenario: Perfil demo y suite de tests arrancan sin bloqueo de credenciales reales
- **WHEN** la aplicación arranca con perfil `demo` (`app.mercadopago.mode=demo`) o con `app.mercadopago.startup-validation-enabled=false` en tests
- **THEN** el validador no bloquea el arranque aunque existan valores placeholder

### Requirement: Single Pricing Source Prepared for Future Discounts
El cálculo de importes de la orden (precio unitario cobrado por ítem, subtotal, comisiones, ganancia neta, descuento y total final) MUST centralizarse en un único servicio de pricing, persistiendo `unit_price_snapshot` en cada ítem y garantizando que la suma enviada a MercadoPago coincida exactamente con `order.total_amount`.

#### Scenario: Total de preferencia coincide exactamente con order.total_amount desde el servicio de pricing
- **WHEN** se procesa un checkout web con múltiples ítems
- **THEN** `order.subtotal_amount`, `order.discount_amount`, `order.total_amount`, `order_items.unit_price_snapshot` y los ítems enviados a MercadoPago provienen del mismo resultado de pricing y la suma de los ítems de la preferencia es igual a `order.total_amount`
