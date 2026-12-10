# Spec Delta

## Purpose

Define el entorno opcional de demostración local del backend (seeder idempotente de catálogo y zonas de envío, pasarela de pago simulada y endpoint de simulación de pago) garantizando aislamiento estricto respecto del modo productivo `live`.

## ADDED Requirements

### Requirement: Optional Idempotent Demo Catalog and Shipping Seeder
Cuando la propiedad `app.demo.enabled` sea `true` (por defecto `false`, activada en el perfil `demo`), el sistema MUST ejecutar de forma idempotente un cargador de datos de demostración para la tienda por defecto con categorías activas, emprendedores activos con perfil público completo, productos activos con imágenes aprobadas (`APPROVED`, incluyendo al menos uno con `stock_available = 0` y uno con `stock_available = 1`) y zonas de envío configuradas por código postal.

#### Scenario: Arranque repetido con modo demo habilitado no duplica datos
- **WHEN** la aplicación arranca dos veces consecutivas con `app.demo.enabled=true`
- **THEN** el catálogo público expone categorías, emprendedores con perfil público, productos aprobados (incluyendo al menos uno sin stock) y zonas de envío sin duplicar registros

#### Scenario: Arranque por defecto no carga datos demo
- **WHEN** la aplicación arranca sin habilitar `app.demo.enabled` (valor por defecto `false`)
- **THEN** el cargador de datos demo no se ejecuta y solo corre la inicialización base de tienda y administrador

### Requirement: Demo Payment Gateway Mode Isolated from Live Mode
El sistema MUST seleccionar la implementación de pasarela de pago mediante `app.mercadopago.mode` con valor por defecto `live`. Cuando `app.mercadopago.mode=demo`, la creación de preferencia de checkout MUST generar un identificador simulado sin llamar a APIs externas y devolver una `checkoutUrl` apuntando a `{frontendBaseUrl}/checkout/return?orderNumber={orderNumber}&token={publicAccessToken}&demo=true`.

#### Scenario: Checkout en modo demo redirige al retorno local sin llamar a MercadoPago
- **WHEN** `app.mercadopago.mode=demo` y un cliente envía un `POST /api/v1/public/checkout` válido
- **THEN** el sistema reserva stock, crea la orden en `PENDING_PAYMENT` y responde `HTTP 201 Created` con `checkoutUrl` apuntando a `/checkout/return?orderNumber=...&token=...&demo=true`

### Requirement: Demo Payment Simulation Endpoint Strictly Disabled in Live Mode
Exclusivamente cuando `app.mercadopago.mode=demo`, el sistema MUST exponer `POST /api/v1/public/demo/orders/{orderNumber}/simulate-payment?token={token}&outcome={approved|rejected}`. Al aprobar, MUST ejecutar el flujo real de liquidación de pago pasando la orden a `PAID_PENDING_DISPATCH` (o `PAID_STOCK_CONFLICT` si corresponde); al rechazar, MUST cancelar la orden y liberar el stock reservado. Cuando `app.mercadopago.mode=live`, este endpoint MUST NO existir.

#### Scenario: Simulacion de pago aprobado en modo demo actualiza la orden y habilita WhatsApp
- **WHEN** `app.mercadopago.mode=demo` y se invoca `POST /api/v1/public/demo/orders/{orderNumber}/simulate-payment?token={token}&outcome=approved` sobre una orden `PENDING_PAYMENT`
- **THEN** el sistema responde `HTTP 200 OK` con el estado actualizado `PAID_PENDING_DISPATCH` y un `whatsappUrl` válido

#### Scenario: Simulacion de pago rechazado en modo demo cancela y libera stock
- **WHEN** `app.mercadopago.mode=demo` y se invoca `POST /api/v1/public/demo/orders/{orderNumber}/simulate-payment?token={token}&outcome=rejected` sobre una orden `PENDING_PAYMENT`
- **THEN** el sistema responde `HTTP 200 OK` con estado `CANCELLED` y restaura el `stockAvailable` de los productos reservados

#### Scenario: Endpoint de simulacion ausente cuando el modo es live
- **WHEN** `app.mercadopago.mode=live` (configuración por defecto) y se invoca `POST /api/v1/public/demo/orders/{orderNumber}/simulate-payment`
- **THEN** el sistema rechaza la solicitud sin exponer el controlador demo (`HTTP 404 Not Found` o `HTTP 401/403` según el filtro de seguridad para rutas inexistentes)
