# admin-ledger-web Specification

## Purpose

Define la pantalla maestro-detalle `/admin/cuenta-corriente` para visualizar saldos consolidados por emprendedor, inspeccionar extractos paginados filtrables, registrar liquidaciones (payouts) y ajustes manuales protegidos contra doble envío, y exportar extractos en CSV.

## Requirements

### Requirement: Master-Detail Merchant Balances and Paginated Ledger Statement
La pantalla `/admin/cuenta-corriente` MUST mostrar los saldos consolidados desde `GET /api/v1/admin/ledger/balances` y, al seleccionar un emprendedor, consultar su extracto paginado en `GET /api/v1/admin/merchants/{merchantId}/ledger` con filtros por `entryType` (`SALE_CREDIT`, `SALE_REVERSAL`, `PAYOUT_DEBIT`, `MANUAL_ADJUSTMENT`) y fechas `LocalDate` (`from`, `to`).

#### Scenario: Seleccion de emprendedor carga su extracto filtrable
- **WHEN** el administrador selecciona un emprendedor en el panel de saldos y filtra por `entryType = "PAYOUT_DEBIT"` entre dos fechas `YYYY-MM-DD`
- **THEN** la aplicación consulta `GET /api/v1/admin/merchants/{merchantId}/ledger` con esos parámetros y renderiza los movimientos paginados con badges diferenciados por tipo y montos en ARS

### Requirement: Idempotent Merchant Payout Registration
El extracto MUST incluir **"Registrar Pago / Liquidación"** (deshabilitado si `currentBalance <= 0`) conectado a `POST .../ledger/payouts` con botón **"Liquidar saldo total"**, selector de medio de pago prefijado en `notes` e `idempotencyKey` generado al abrir el modal (regenerado solo si cambia el monto, nunca en submit). Al confirmar MUST refrescar el extracto y `/admin/ledger/balances`.

#### Scenario: Liquidacion total con proteccion de idempotencia y refresco dual
- **WHEN** el administrador abre "Registrar Pago / Liquidación" para un emprendedor con saldo `$45.000`, hace clic en "Liquidar saldo total", elige "Transferencia", agrega una nota y confirma
- **THEN** la aplicación envía `POST /api/v1/admin/merchants/{merchantId}/ledger/payouts` con `amount: 45000`, `notes` prefijado con `[Transferencia]` y el `idempotencyKey` estable de esa sesión del modal; tras el éxito se actualizan tanto el extracto como el saldo consolidado a `$0`

### Requirement: Idempotent Manual Ledger Adjustment Registration
El extracto del emprendedor MUST incluir el botón secundario **"Registrar ajuste manual"** conectado a `POST /api/v1/admin/merchants/{merchantId}/ledger/adjustments` permitiendo monto positivo o negativo (`!= 0`), motivo obligatorio (`reason`) y la misma política de `idempotencyKey` estable por apertura/cambio de monto. Tras el éxito MUST refrescar el extracto y los saldos consolidados.

#### Scenario: Registro de ajuste manual negativo con motivo obligatorio
- **WHEN** el administrador registra un ajuste manual de `-2500` con motivo `"Descuento por rotura de packaging"` y confirma
- **THEN** se invoca `POST /api/v1/admin/merchants/{merchantId}/ledger/adjustments` con el `idempotencyKey` del modal, se agrega el movimiento `MANUAL_ADJUSTMENT` al extracto y se actualiza `currentBalance` en ambos paneles

### Requirement: Merchant Ledger CSV Export
El extracto del emprendedor MUST ofrecer el botón **"Descargar Extracto (CSV)"** conectado a `GET /api/v1/admin/merchants/{merchantId}/ledger/export` mediante descarga binaria (`apiFetchBlob`), respetando los filtros `from` y `to` activos (`LocalDate`) y disparando la descarga del archivo CSV en el navegador.

#### Scenario: Descarga de extracto CSV con rango de fechas aplicado
- **WHEN** el administrador selecciona un rango `from`/`to` en el extracto de un emprendedor y hace clic en "Descargar Extracto (CSV)"
- **THEN** la aplicación descarga el archivo CSV retornado por `GET /api/v1/admin/merchants/{merchantId}/ledger/export?from=...&to=...` con el nombre sugerido por el servidor o un fallback legible por marca
