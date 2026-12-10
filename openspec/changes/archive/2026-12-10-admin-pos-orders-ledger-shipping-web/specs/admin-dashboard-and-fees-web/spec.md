# Spec Delta

## MODIFIED Requirements

### Requirement: Real-Time Operational Alerts and Rankings
El dashboard `/admin` MUST mostrar alertas operativas en tiempo real (`ordersPendingDispatch`, `ordersWithStockConflict`, `overdueIgLiveReservations`, `redStockProducts`, `yellowStockProducts`, `totalMerchantDebt` en ARS, `currentMonthPendingFees` y `currentMonthOverdueFees`) y un bloque compacto de rankings con Top Emprendedores (`topMerchants`) y Top Productos (`topProducts`). Las tarjetas de alertas vinculadas a órdenes MUST navegar a `/admin/ordenes` con el parámetro `status` preaplicado en la URL (`?status=PAID_PENDING_DISPATCH`, `?status=PAID_STOCK_CONFLICT` y `?status=RESERVED_IG_LIVE` respectivamente).

#### Scenario: Visualizacion de alertas operativas y rankings del periodo
- **WHEN** el backend retorna alertas activas y rankings con datos para el período consultado
- **THEN** el dashboard resalta visualmente los conteos operativos con la deuda acumulada en ARS y lista ordenadamente los Top Emprendedores y Top Productos

#### Scenario: Navegacion filtrada desde alertas de ordenes hacia la bandeja
- **WHEN** el administrador hace clic en la tarjeta de alerta "Conflicto de stock" (`ordersWithStockConflict`) en `/admin`
- **THEN** la aplicación navega a `/admin/ordenes?status=PAID_STOCK_CONFLICT` mostrando directamente las órdenes con conflicto de stock
