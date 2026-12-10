# Spec Delta

## MODIFIED Requirements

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
