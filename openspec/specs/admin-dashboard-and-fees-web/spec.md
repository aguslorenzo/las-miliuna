# admin-dashboard-and-fees-web Specification

## Purpose

Define la pantalla principal del Panel de Administración (`/admin`) con filtro de período en horario Argentina, tarjetas KPI financieras y de canales/medios de pago, alertas operativas en tiempo real, gráfico diario de evolución de ventas, rankings del período y módulo integrado de control y cobro de cuotas mensuales con recordatorio vía WhatsApp.

## Requirements

### Requirement: Dashboard Period Filter and Core KPI Cards
La ruta `/admin` MUST inicializar el rango de fechas del día 1 del mes calendario actual hasta hoy en horario Argentina, consultar `GET /api/v1/admin/dashboard/summary` y `GET /api/v1/admin/dashboard/rankings` y mostrar 4 tarjetas KPI: Ventas Totales con Ingresos Propios, Desglose por Método de Pago (`CASH`, `CARD`, `TRANSFER_QR`, `MERCADOPAGO`), Desglose por Canal (`IN_STORE`, `WEB`, `ONLINE_IG_LIVE`) y Transacciones con Ticket Promedio en ARS.

#### Scenario: Carga inicial del dashboard con metricas y desgloses completos
- **WHEN** el administrador abre `/admin`
- **THEN** la pantalla consulta `summary` y `rankings` para el mes actual en horario Argentina y muestra las 4 tarjetas KPI con todos los métodos de pago y canales listados (en `$0` / `0%` si no tuvieron ventas en el período)

#### Scenario: Actualizacion manual de rango de fechas
- **WHEN** el administrador modifica `from` y `to` y presiona actualizar
- **THEN** la pantalla vuelve a consultar `summary` y `rankings` con las fechas seleccionadas y actualiza KPIs, gráfico diario y rankings

### Requirement: Real-Time Operational Alerts and Rankings
El dashboard `/admin` MUST mostrar alertas operativas en tiempo real (`ordersPendingDispatch`, `ordersWithStockConflict`, `overdueIgLiveReservations`, `redStockProducts`, `yellowStockProducts`, `totalMerchantDebt` en ARS, `currentMonthPendingFees` y `currentMonthOverdueFees`) y un bloque compacto de rankings con Top Emprendedores (`topMerchants`) y Top Productos (`topProducts`). Las tarjetas de alertas vinculadas a órdenes MUST navegar a `/admin/ordenes` con el parámetro `status` preaplicado en la URL (`?status=PAID_PENDING_DISPATCH`, `?status=PAID_STOCK_CONFLICT` y `?status=RESERVED_IG_LIVE` respectivamente).

#### Scenario: Visualizacion de alertas operativas y rankings del periodo
- **WHEN** el backend retorna alertas activas y rankings con datos para el período consultado
- **THEN** el dashboard resalta visualmente los conteos operativos con la deuda acumulada en ARS y lista ordenadamente los Top Emprendedores y Top Productos

#### Scenario: Navegacion filtrada desde alertas de ordenes hacia la bandeja
- **WHEN** el administrador hace clic en la tarjeta de alerta "Conflicto de stock" (`ordersWithStockConflict`) en `/admin`
- **THEN** la aplicación navega a `/admin/ordenes?status=PAID_STOCK_CONFLICT` mostrando directamente las órdenes con conflicto de stock

### Requirement: Interactive Daily Sales SVG Chart
El dashboard `/admin` MUST renderizar un gráfico SVG propio de evolución diaria basado en `dailySeries`, con eje Y formateado en ARS, eje X en formato `dd/MM`, tooltip interactivo al pasar el cursor o enfocar un día mostrando fecha, facturación en ARS y cantidad de órdenes, y manejo seguro cuando `maxRevenue === 0` (sin generar coordenadas `NaN`).

#### Scenario: Interaccion con el grafico diario de ventas
- **WHEN** el administrador pasa el cursor o enfoca un punto o barra del gráfico diario
- **THEN** el componente muestra un tooltip con la fecha del día, la facturación en ARS (`grossRevenue`) y la cantidad de órdenes (`orderCount`)

#### Scenario: Rango de fechas sin ventas renderiza de forma segura sin NaN
- **WHEN** todos los días de `dailySeries` tienen `grossRevenue === 0`
- **THEN** el gráfico renderiza sin errores ni atributos SVG `NaN` usando un fallback seguro (`Math.max(maxRevenue, 1)`) y mostrando indicación clara de período sin ventas

### Requirement: Integrated Monthly Fees Control and WhatsApp Reminder
El dashboard `/admin` MUST incluir el bloque de Control de Cuotas Mensuales con selector `YYYY-MM` conectado a `GET /api/v1/admin/fees?period=YYYY-MM`, mostrando monto esperado, vencimiento, estado (`PAGADA`, `PENDIENTE`, `VENCIDA`), modal "Cobrar" (`POST /api/v1/admin/merchants/{merchantId}/fees/pay` con `CASH` o `TRANSFER_QR`) y botón "Notificar" hacia `wa.me` cuando `contactPhone` esté disponible.

#### Scenario: Cobro exitoso de cuota mensual actualiza tabla y resumen del dashboard
- **WHEN** el administrador abre el modal "Cobrar" para un emprendedor con cuota `PENDING` o `OVERDUE`, elige método `TRANSFER_QR` y confirma el pago
- **THEN** el sistema invoca `POST /api/v1/admin/merchants/{merchantId}/fees/pay`, cierra el modal, muestra la cuota como `PAGADA` y refresca `GET /api/v1/admin/dashboard/summary` reflejando el nuevo ingreso por cuotas y la reducción de alertas

#### Scenario: Recordatorio de cuota por WhatsApp con telefono presente o ausente
- **WHEN** un emprendedor tiene `contactPhone` registrado (ej. `+54 9 2494-112233`) y el administrador hace clic en "Notificar"
- **THEN** se abre en nueva pestaña `https://wa.me/5492494112233?text=...` con el recordatorio pre-armado; y si `contactPhone` está ausente o vacío, el botón permanece deshabilitado con tooltip `"Sin teléfono registrado"`
