# Spec Delta

## MODIFIED Requirements

### Requirement: Demo Payment Gateway Mode Isolated from Live Mode
El sistema MUST seleccionar la implementación de pasarela de pago mediante `app.mercadopago.mode` con valor por defecto `live`, y restringir el registro de la pasarela demo estrictamente a cuando el perfil de Spring `demo` (`@Profile("demo")`) esté activo junto con `app.mercadopago.mode=demo`. Cuando ambos estén activos, la creación de preferencia de checkout MUST generar un identificador simulado sin llamar a APIs externas y devolver una `checkoutUrl` apuntando a `{frontendBaseUrl}/checkout/return?orderNumber={orderNumber}&token={publicAccessToken}&demo=true`.

#### Scenario: Checkout en modo demo redirige al retorno local sin llamar a MercadoPago
- **WHEN** el perfil `demo` está activo, `app.mercadopago.mode=demo` y un cliente envía un `POST /api/v1/public/checkout` válido
- **THEN** el sistema reserva stock, crea la orden en `PENDING_PAYMENT` y responde `HTTP 201 Created` con `checkoutUrl` apuntando a `/checkout/return?orderNumber=...&token=...&demo=true`

### Requirement: Demo Payment Simulation Endpoint Strictly Disabled in Live Mode
Exclusivamente cuando el perfil de Spring `demo` (`@Profile("demo")`) esté activo y `app.mercadopago.mode=demo`, el sistema MUST exponer `POST /api/v1/public/demo/orders/{orderNumber}/simulate-payment?token={token}&outcome={approved|rejected}`. Al aprobar, MUST ejecutar el flujo real de liquidación de pago pasando la orden a `PAID_PENDING_DISPATCH` (o `PAID_STOCK_CONFLICT` si corresponde); al rechazar, MUST cancelar la orden y liberar el stock reservado. Cuando el perfil `demo` no esté activo o `app.mercadopago.mode=live`, este endpoint MUST NO existir.

#### Scenario: Simulacion de pago aprobado en modo demo actualiza la orden y habilita WhatsApp
- **WHEN** el perfil `demo` está activo, `app.mercadopago.mode=demo` y se invoca `POST /api/v1/public/demo/orders/{orderNumber}/simulate-payment?token={token}&outcome=approved` sobre una orden `PENDING_PAYMENT`
- **THEN** el sistema responde `HTTP 200 OK` con el estado actualizado `PAID_PENDING_DISPATCH` y un `whatsappUrl` válido

#### Scenario: Simulacion de pago rechazado en modo demo cancela y libera stock
- **WHEN** el perfil `demo` está activo, `app.mercadopago.mode=demo` y se invoca `POST /api/v1/public/demo/orders/{orderNumber}/simulate-payment?token={token}&outcome=rejected` sobre una orden `PENDING_PAYMENT`
- **THEN** el sistema responde `HTTP 200 OK` con estado `CANCELLED` y restaura el `stockAvailable` de los productos reservados

#### Scenario: Endpoint de simulacion ausente cuando el modo es live
- **WHEN** `app.mercadopago.mode=live` (configuración por defecto) y se invoca `POST /api/v1/public/demo/orders/{orderNumber}/simulate-payment`
- **THEN** el sistema rechaza la solicitud sin exponer el controlador demo (`HTTP 404 Not Found` o `HTTP 401/403` según el filtro de seguridad para rutas inexistentes)

#### Scenario: Endpoint de simulacion ausente si falta el perfil demo aunque la propiedad este en demo
- **WHEN** `app.mercadopago.mode=demo` se configura accidentalmente sin activar el perfil `demo` de Spring y se invoca `POST /api/v1/public/demo/orders/{orderNumber}/simulate-payment`
- **THEN** el controlador demo no se registra en el contexto de Spring y la solicitud responde `HTTP 404 Not Found`
