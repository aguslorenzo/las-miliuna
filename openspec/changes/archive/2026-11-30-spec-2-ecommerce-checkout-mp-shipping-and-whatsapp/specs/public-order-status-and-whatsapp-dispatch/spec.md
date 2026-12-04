# public-order-status-and-whatsapp-dispatch Specification

## Purpose

Define el endpoint público seguro de consulta de estado de orden protegido por `publicAccessToken` en tiempo constante (sin exposición de PII ante enumeración de `orderNumber`), la construcción del enlace `wa.me` hacia el WhatsApp de la tienda con el resumen de compra y el puerto extensible de notificaciones de órdenes pagadas.

## ADDED Requirements

### Requirement: Constant-Time Token Protected Public Order Status Endpoint
El sistema MUST exponer `GET /api/v1/public/orders/{orderNumber}?token={publicAccessToken}` validando `storeId`, `orderNumber` y coincidencia en tiempo constante (`MessageDigest.isEqual`) con `order.public_access_token`, respondiendo `HTTP 404 Not Found` si la orden no existe o el token es ausente/inválido.

#### Scenario: Consulta exitosa de resumen de orden con token de acceso valido
- **WHEN** un cliente consulta `GET /api/v1/public/orders/{orderNumber}?token={validToken}` para una orden de la tienda
- **THEN** el sistema responde `HTTP 200 OK` con el estado actual (`status`), `orderNumber`, `mpPaymentId`, `fulfillmentType`, `subtotalAmount`, `totalAmount`, `shippingEstimateAmount`, listado de ítems, resumen de entrega y `whatsappUrl`

#### Scenario: Rechazo con HTTP 404 Not Found ante token ausente o invalido para prevenir enumeracion de PII
- **WHEN** un tercero consulta `GET /api/v1/public/orders/{orderNumber}` sin query param `token` o con un token que no coincide con `public_access_token`
- **THEN** el sistema responde `HTTP 404 Not Found` (`ProblemDetail` en español) sin revelar si el `orderNumber` existe ni exponer datos del comprador

### Requirement: Pre-Built WhatsApp Coordination Link and Notification Port
El endpoint público de estado de orden MUST incluir un `whatsappUrl` (`https://wa.me/{digitsOnlyStoreWhatsappPhone}?text={urlEncodedSummary}`) con el resumen de la orden y entrega; adicionalmente, tras el commit de un pago aprobado el sistema MUST invocar `OrderNotificationPort.notifyOrderPaid(payload)` fuera de la transacción de base de datos usando un DTO inmutable sin abortar el flujo ante fallas de notificación.

#### Scenario: Generacion de enlace wa.me con resumen de compra codificado en URL
- **WHEN** la tienda tiene configurado `whatsapp_phone = "+54 9 351 123-4567"` y se consulta una orden `PAID_PENDING_DISPATCH` con token válido
- **THEN** la respuesta incluye `whatsappUrl` comenzando con `https://wa.me/5493511234567?text=` cuyo texto decodificado contiene el `orderNumber`, los productos comprados, el `mpPaymentId` y la modalidad de entrega
