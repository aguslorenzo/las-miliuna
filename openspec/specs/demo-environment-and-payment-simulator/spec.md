# demo-environment-and-payment-simulator Specification

## Purpose

Define el entorno opcional de demostración local del backend (seeder idempotente de catálogo y zonas de envío, pasarela de pago simulada y endpoint de simulación de pago) garantizando aislamiento estricto respecto del modo productivo `live`.

## Requirements

### Requirement: Optional Idempotent Demo Catalog and Shipping Seeder
Cuando `app.demo.enabled` sea `true` (por defecto `false`, perfil `demo`), el sistema MUST ejecutar de forma idempotente un cargador demo con categorías, emprendedores activos con perfil público y `contactPhone`, productos `APPROVED` (preservando `stock_available = 0` y `stock_available = 1`), zonas de envío, ~10 órdenes demo dentro del mes calendario actual AR sin alterar el stock inicial (3 canales, 4 métodos de pago, `PAID_PENDING_DISPATCH` y 1 reserva `RESERVED_IG_LIVE` vencida) con `order_items` y `SALE_CREDIT`, y 2 cuotas cobradas del mes actual (`CASH` y `TRANSFER_QR`).

#### Scenario: Arranque repetido con modo demo habilitado no duplica datos
- **WHEN** la aplicación arranca dos veces consecutivas con `app.demo.enabled=true`
- **THEN** el catálogo público expone categorías, emprendedores con perfil público y `contactPhone`, productos aprobados (incluyendo al menos uno con `stock_available = 0` y uno con `stock_available = 1`) y zonas de envío sin duplicar registros, y tampoco duplica órdenes demo, asientos de ledger ni pagos de cuotas

#### Scenario: Dashboard en modo demo expone metricas reales del mes actual
- **WHEN** `app.demo.enabled=true` y un administrador consulta `GET /api/v1/admin/dashboard/summary` y `GET /api/v1/admin/fees` para el mes actual
- **THEN** `grossRevenue`, `orderCount`, `storeCommissionsIncome`, `monthlyFeesIncome` y `alerts.totalMerchantDebt` son mayores a cero, existen ventas en los 3 canales y 4 métodos de pago, y las cuotas incluyen registros `PAID` e impagos con `contactPhone`

#### Scenario: Arranque por defecto no carga datos demo
- **WHEN** la aplicación arranca sin habilitar `app.demo.enabled` (valor por defecto `false`)
- **THEN** el cargador de datos demo no se ejecuta y solo corre la inicialización base de tienda y administrador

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
