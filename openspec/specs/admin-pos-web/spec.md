# admin-pos-web Specification

## Purpose

Define la interfaz administrativa `/admin/pos` para operar la caja presencial (`IN_STORE`) y registrar reservas de Instagram Live (`RESERVED_IG_LIVE`), con búsqueda rápida por nombre o SKU exacto, carrito validado contra stock disponible y manejo de conflictos de inventario.

## Requirements

### Requirement: Fast POS Product Search and Direct SKU Add
La pantalla `/admin/pos` MUST consultar productos vendibles en POS desde `GET /api/v1/admin/pos/products` con búsqueda por texto (`q`), filtro opcional por emprendedor (`merchantId`) y paginación. Si el operador ingresa un SKU exacto y presiona `Enter`, MUST agregar automáticamente 1 unidad al carrito POS (validando `stockAvailable`).

#### Scenario: Agregar producto directo al presionar Enter con SKU exacto
- **WHEN** el administrador escribe `"CER-001"` en el buscador POS y presiona `Enter`
- **THEN** la aplicación consulta `GET /api/v1/admin/pos/products?sku=CER-001`, valida `stockAvailable`, suma 1 unidad al carrito POS si hay stock disponible y mantiene el foco listo para la siguiente búsqueda

#### Scenario: Bloqueo al superar el stock disponible en el carrito POS
- **WHEN** el administrador intenta incrementar la cantidad de un ítem del carrito POS por encima de su `stockAvailable`
- **THEN** la interfaz impide superar `stockAvailable` y muestra un aviso indicando el máximo disponible

### Requirement: In-Store Immediate Sale Flow
La pantalla `/admin/pos` MUST permitir registrar ventas presenciales vía `POST /api/v1/admin/pos/sales` con ítems del carrito, método de pago obligatorio (`CASH`, `CARD`, `TRANSFER_QR`) y campos opcionales (`customerName`, `customerPhone`, `notes`). Tras `201 Created`, MUST limpiar el carrito, refrescar stock POS y mostrar un resumen de la venta con botón **"Nueva venta"**.

#### Scenario: Confirmacion exitosa de venta presencial en efectivo
- **WHEN** el administrador tiene productos en el carrito POS, selecciona modo Venta Presencial, elige `CASH` y confirma
- **THEN** se invoca `POST /api/v1/admin/pos/sales`, se muestra el resumen con número de orden y total en ARS, se limpia el carrito y se refresca el listado POS para reflejar el nuevo stock

### Requirement: Instagram Live Reservation Flow
La pantalla `/admin/pos` MUST ofrecer un modo **Reserva IG Live** (`POST /api/v1/admin/pos/reservations`) con `@usuario` (`customerIgHandle`) como campo principal (sin email), más campos opcionales secundarios (`customerName`, `customerPhone`, `notes` y `reservationExpiresAt` con presets rápidos). MUST exigir al menos `customerIgHandle` o `customerName` y mostrar link a WhatsApp (`wa.me`) al crear si hay teléfono.

#### Scenario: Creacion rapida de reserva IG Live con handle y telefono
- **WHEN** el administrador agrega productos al carrito, cambia a modo Reserva IG Live, ingresa `@carla.deco`, un teléfono y selecciona vencimiento `+48h`, y confirma
- **THEN** se invoca `POST /api/v1/admin/pos/reservations` sin enviar email, se muestra el resumen de la reserva creada con número de orden, botón WhatsApp con mensaje pre-armado y opción de nueva operación

### Requirement: POS Stock Conflict Recovery
Ante una respuesta `HTTP 409 Conflict` en `POST /api/v1/admin/pos/sales` o `POST /api/v1/admin/pos/reservations`, la pantalla `/admin/pos` MUST mostrar el mensaje en español del `ProblemDetail` recibido y refrescar automáticamente los productos POS para que el operador visualice el stock real actualizado.

#### Scenario: Conflicto de stock 409 al confirmar venta o reserva
- **WHEN** otro canal agota el stock antes de confirmar en caja y el backend responde `409 Conflict`
- **THEN** se muestra la alerta en español con el detalle del error sin perder el carrito actual y se recarga `GET /api/v1/admin/pos/products` para actualizar las disponibilidades
