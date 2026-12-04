# ecommerce-checkout-and-ttl-reservation Specification

## Purpose

Define el proceso de checkout web con validación de modo operativo (`@RequireOnlineStoreOpen`), reserva temporal atómica de stock (TTL) con bloqueo pesimista determinístico sin retener locks de base de datos durante llamadas HTTP a MercadoPago, regla contable de envío informativo (`total_amount == subtotal_amount`), compensación ante fallas del gateway y expiración automática de reservas vencidas.

## ADDED Requirements

### Requirement: Online Store Operational Guard on Checkout
El endpoint `POST /api/v1/public/checkout` MUST estar protegido con `@RequireOnlineStoreOpen` para rechazar cualquier intento de compra web mientras el local físico esté abierto en modo `POS_OPEN_WEB_PAUSED`.

#### Scenario: Bloqueo de checkout con HTTP 423 Locked cuando la tienda web esta pausada
- **WHEN** la tienda se encuentra en modo `POS_OPEN_WEB_PAUSED` y un cliente envía `POST /api/v1/public/checkout`
- **THEN** el sistema rechaza la petición antes de tocar inventario y responde `HTTP 423 Locked` con `ProblemDetail` RFC 7807 en español (`errorCode: "STORE_WEB_PAUSED"`)

### Requirement: Pessimistic Stock Reservation and Informative Shipping Accounting Rule
En la primera fase transaccional del checkout, el sistema MUST bloquear las filas de `products` con `SELECT ... FOR UPDATE` ordenadas por `id ASC`, validar que pertenezcan a la tienda con `is_active = true`, `channel_visibility IN ('BOTH', 'WEB_ONLY')` y `stock_available >= quantity`, mover `quantity` de `stock_available` a `stock_reserved` y persistir la orden en `PENDING_PAYMENT` con `total_amount` estrictamente igual a `subtotal_amount`.

#### Scenario: Concurrencia real sobre pieza unica entre dos checkouts simultaneos
- **WHEN** dos clientes envían `POST /api/v1/public/checkout` simultáneamente por el mismo producto con `stock_available = 1`
- **THEN** la primera transacción adquiere el lock pesimista, deja `stock_available = 0` y `stock_reserved = 1`, mientras la segunda recibe `HTTP 409 Conflict` (`ProblemDetail` en español) sin generar stock negativo

#### Scenario: Calculo de total_amount igual a subtotal_amount con envio solo informativo
- **WHEN** un cliente realiza `POST /api/v1/public/checkout` con productos que suman `$24.000,00`, `fulfillmentType = "SHIPPING"` y código postal `"5000"` cuya zona estima `$4.500,00`
- **THEN** la orden se persiste con `subtotal_amount = 24000.00`, `shipping_amount = 4500.00` (solo informativo) y `total_amount = 24000.00`, y la preferencia enviada a MercadoPago cobra únicamente `$24.000,00`

### Requirement: Non-Transactional MercadoPago Preference Creation and Automatic Compensation
El sistema MUST invocar a la API REST de MercadoPago (`RestClient` con timeouts explícitos) fuera de toda transacción de base de datos tras confirmar la reserva inicial, guardando `mp_preference_id` en una segunda transacción si tiene éxito o ejecutando una transacción de compensación que devuelva `stock_reserved` a `stock_available` y marque la orden como `CANCELLED` si MercadoPago falla.

#### Scenario: Creacion exitosa de preferencia MercadoPago y retorno de URL y token
- **WHEN** la reserva inicial se confirma y MercadoPago responde exitosamente con `preferenceId` e `initPoint`
- **THEN** el sistema actualiza `mp_preference_id` en la orden y responde `HTTP 201 Created` con `{ orderId, orderNumber, publicAccessToken, checkoutUrl, reservationExpiresAt, subtotalAmount, totalAmount, shippingEstimateAmount }`

#### Scenario: Compensacion automatica de stock si falla o da timeout la API de MercadoPago
- **WHEN** la reserva inicial movió 1 unidad a `stock_reserved` pero la llamada HTTP a MercadoPago lanza error o timeout
- **THEN** el sistema revierte `stock_reserved` de vuelta a `stock_available`, actualiza la orden a `CANCELLED` y devuelve un error `ProblemDetail` en español al cliente sin dejar stock bloqueado

### Requirement: Isolated TTL Reservation Expiration Job
El sistema MUST ejecutar un job `@Scheduled` que busque órdenes en `PENDING_PAYMENT` con `reservation_expires_at` vencido (respetando un margen de gracia configurable) mediante `FOR UPDATE SKIP LOCKED` y procese cada orden en su propia transacción independiente (`REQUIRES_NEW`), devolviendo `stock_reserved` a `stock_available` y marcándola como `EXPIRED`.

#### Scenario: Expiracion automatica de orden vencida y liberacion de stock reservado
- **WHEN** una orden en estado `PENDING_PAYMENT` supera su `reservation_expires_at` más el margen de gracia y se ejecuta el job de expiración
- **THEN** el sistema devuelve las cantidades de `stock_reserved` a `stock_available` en cada producto y cambia el estado de la orden a `EXPIRED`
