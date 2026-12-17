# Spec Delta

## MODIFIED Requirements

### Requirement: Checkout Outcome and Conflict Handling
Al confirmar `POST /api/v1/public/checkout`, el frontend MUST: ante `201 Created`, conservar el carrito sin vaciarlo todavía, persistir en `localStorage` la orden `PENDING_PAYMENT` activa (`orderNumber`, `publicAccessToken`, `checkoutUrl`, `reservationExpiresAt`) y redirigir a `checkoutUrl`; ante `423 Locked`, mostrar aviso de tienda pausada y refrescar estado; y ante `409 Conflict`, mostrar `detail` sin vaciar el carrito. Mientras exista una orden pendiente vigente, `CartDrawer` y `CheckoutModal` MUST ofrecer **"Retomar pago en Mercado Pago"** para evitar colisiones con la propia reserva en piezas únicas (`stockAvailable === 1`).

#### Scenario: Confirmacion exitosa vacia el carrito y redirige a checkoutUrl
- **WHEN** `POST /api/v1/public/checkout` responde `HTTP 201 Created` con `orderNumber`, `publicAccessToken`, `checkoutUrl` y `reservationExpiresAt`
- **THEN** el carrito se conserva hasta confirmar el pago en retorno, se persiste la orden pendiente activa en `localStorage` y el navegador redirige a `checkoutUrl`

#### Scenario: Cliente vuelve atras desde MercadoPago y retoma pago sin chocar con su propia reserva
- **WHEN** el comprador vuelve a la tienda sin completar el pago mientras su reserva de 15 minutos sigue vigente y abre el carrito o el modal de checkout
- **THEN** la interfaz muestra un aviso con botón **"Retomar pago en Mercado Pago"** que redirige a la `checkoutUrl` vigente sin crear una orden duplicada

#### Scenario: Conflicto de stock 409 informa al comprador sin perder el carrito
- **WHEN** `POST /api/v1/public/checkout` responde `HTTP 409 Conflict` porque otro cliente compró la última unidad
- **THEN** el modal muestra el mensaje de error en español del backend, conserva los ítems del carrito para que el usuario ajuste cantidades y refresca la disponibilidad

### Requirement: Checkout Return Screen with Order Tracking, WhatsApp CTA, and Demo Simulator
La aplicación MUST montar `/checkout/return` y `/checkout/retorno` consultando `GET /api/v1/public/orders/{orderNumber}?token={token}` y reconciliando vía `POST /api/v1/public/orders/{orderNumber}/sync-payment` en modo no-demo mientras esté `PENDING_PAYMENT`. Al confirmarse un estado pagado, MUST vaciar el carrito y limpiar la orden pendiente en `localStorage`, mostrando el botón prominente a `whatsappUrl`. En `PENDING_PAYMENT`, MUST ofrecer **"Continuar pago en Mercado Pago"** si `checkoutUrl` está vigente y dejar WhatsApp como acción secundaria/discreta. Si `demo=true` y `PENDING_PAYMENT`, MUST conservar el simulador demo.

#### Scenario: Retorno de orden pagada muestra resumen y boton de WhatsApp
- **WHEN** el comprador accede a `/checkout/return?orderNumber=MLU-0001&token=abc&payment_id=999` y la consulta/sincronización con el backend devuelve `status = "PAID_PENDING_DISPATCH"` con `whatsappUrl`
- **THEN** el carrito y la orden pendiente en `localStorage` se vacían automáticamente, y la pantalla muestra la confirmación de pago, el listado de ítems, el resumen de entrega y el botón principal prominente de WhatsApp

#### Scenario: Retorno en estado PENDING_PAYMENT permite continuar pago y mantiene WhatsApp secundario
- **WHEN** el comprador accede a `/checkout/return?orderNumber=MLU-0001&token=abc` y el backend devuelve `status = "PENDING_PAYMENT"` con `checkoutUrl` vigente
- **THEN** la pantalla conserva el carrito, ofrece el botón **"Continuar pago en Mercado Pago"** y "Actualizar estado", y muestra el enlace de WhatsApp de forma secundaria/discreta

#### Scenario: Retorno en modo demo permite simular pago aprobado en vivo
- **WHEN** el comprador accede a `/checkout/return?orderNumber=MLU-0001&token=abc&demo=true` y el estado es `PENDING_PAYMENT`
- **THEN** se muestra el recuadro de "Modo Demo" y al hacer clic en "Simular pago aprobado" se invoca el endpoint demo y la pantalla actualiza al estado `PAID_PENDING_DISPATCH` vaciando el carrito y habilitando el botón principal de WhatsApp
