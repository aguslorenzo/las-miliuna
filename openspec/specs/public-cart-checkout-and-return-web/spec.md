# public-cart-checkout-and-return-web Specification

## Purpose

Define el comportamiento del carrito global persistido, el flujo de checkout web con estimación informativa de envío y pago por MercadoPago, y la pantalla pública de retorno de orden con seguimiento de estado, botón de WhatsApp y simulación de pago en modo demo.

## Requirements

### Requirement: Persistent Global Cart with Stock Validation and Drawer
El estado del carrito MUST estar disponible globalmente en toda la tienda pública (encabezado, Inicio y Catálogo), persistirse en `localStorage`, reflejar el contador total de unidades en el ícono del carrito y validar las cantidades agregadas o incrementadas contra `stockAvailable` del producto. Abrir el carrito MUST desplegar el drawer lateral completo con listado de ítems, controles de cantidad, eliminación, subtotal y acceso al checkout, refrescando el estado operativo de la tienda para mostrar el aviso de "modo vidriera" arriba del botón "Finalizar compra" deshabilitado cuando `operationalMode === 'POS_OPEN_WEB_PAUSED'`.

#### Scenario: Carrito persiste entre recargas y respeta stock disponible
- **WHEN** un visitante agrega un producto con `stockAvailable = 2`, intenta incrementar la cantidad a `3` y luego recarga la página
- **THEN** la cantidad permanece limitada a `2` con aviso claro de stock máximo disponible y el carrito conserva los ítems tras la recarga

#### Scenario: Carrito bloquea inicio de checkout en modo vidriera con estado refrescado
- **WHEN** el visitante abre el drawer del carrito mientras la tienda está en `POS_OPEN_WEB_PAUSED`
- **THEN** el drawer refresca el estado operativo, muestra el aviso de modo vidriera directamente arriba del botón de compra y mantiene deshabilitado el botón "Finalizar compra"

### Requirement: Real Checkout Modal Aligned to Backend and Informational Shipping Estimate
El modal de checkout MUST enviar `POST /api/v1/public/checkout` con ítems, `fulfillmentType` (`STORE_PICKUP` o `SHIPPING`), datos del comprador y `shippingAddress` si aplica. MercadoPago MUST ser el único medio online y cobrar solo el subtotal de productos. Al elegir `SHIPPING` con código postal, MUST consultar `GET /api/v1/public/shipping/estimate` y destacar la zona coincidente junto al código postal ingresado como dato informativo coordinado aparte por WhatsApp.

#### Scenario: Estimacion de envio por codigo postal no se suma al total de MercadoPago
- **WHEN** el comprador selecciona envío a domicilio e ingresa el código postal `7000` que coincide con la zona `"Tandil"` de `$4500` para un carrito de `$25000`
- **THEN** el modal muestra el texto destacado indicando zona y CP (por ejemplo `"Estimado para Tandil (CP 7000): $4.500 — se coordina aparte con Mili"`) y muestra `$25.000` como total a pagar en MercadoPago

### Requirement: Checkout Outcome and Conflict Handling
Al confirmar `POST /api/v1/public/checkout`, el frontend MUST: vaciar el carrito y redirigir a `checkoutUrl` ante `201 Created`; mostrar aviso de tienda pausada y refrescar el estado operativo ante `423 Locked`; y mostrar el mensaje `detail` del backend sin vaciar el carrito mientras refresca disponibilidad ante `409 Conflict`.

#### Scenario: Confirmacion exitosa vacia el carrito y redirige a checkoutUrl
- **WHEN** `POST /api/v1/public/checkout` responde `HTTP 201 Created` con `checkoutUrl`
- **THEN** el carrito se vacía tanto en memoria como en `localStorage` y el navegador redirige a `checkoutUrl`

#### Scenario: Conflicto de stock 409 informa al comprador sin perder el carrito
- **WHEN** `POST /api/v1/public/checkout` responde `HTTP 409 Conflict` porque otro cliente compró la última unidad
- **THEN** el modal muestra el mensaje de error en español del backend, conserva los ítems del carrito para que el usuario ajuste cantidades y refresca la disponibilidad

### Requirement: Checkout Return Screen with Order Tracking, WhatsApp CTA, and Demo Simulator
La aplicación MUST montar la pantalla de retorno en `/checkout/return` y `/checkout/retorno`, consultando `GET /api/v1/public/orders/{orderNumber}?token={token}`. MUST mostrar el estado real de la orden (con botón actualizar y polling acotado en `PENDING_PAYMENT`), resumen de ítems, totales y botón principal a `whatsappUrl`. Si `demo=true` y `status === 'PENDING_PAYMENT'`, MUST mostrar botones de "Modo Demo" para simular pago aprobado o rechazado.

#### Scenario: Retorno de orden pagada muestra resumen y boton de WhatsApp
- **WHEN** el comprador accede a `/checkout/return?orderNumber=MLU-0001&token=abc` y el backend devuelve `status = "PAID_PENDING_DISPATCH"` con `whatsappUrl`
- **THEN** la pantalla muestra la confirmación de pago, el listado de ítems, el resumen de entrega y un botón principal que abre `whatsappUrl` en una nueva pestaña

#### Scenario: Retorno en modo demo permite simular pago aprobado en vivo
- **WHEN** el comprador accede a `/checkout/return?orderNumber=MLU-0001&token=abc&demo=true` y el estado es `PENDING_PAYMENT`
- **THEN** se muestra el recuadro de "Modo Demo" y al hacer clic en "Simular pago aprobado" se invoca el endpoint demo y la pantalla actualiza al estado `PAID_PENDING_DISPATCH` con el botón de WhatsApp
