# Spec Delta

## MODIFIED Requirements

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
