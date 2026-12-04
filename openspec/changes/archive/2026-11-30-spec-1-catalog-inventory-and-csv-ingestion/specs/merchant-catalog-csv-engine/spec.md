# merchant-catalog-csv-engine Specification

## Purpose
Define el motor de exportación e importación CSV de catálogo por emprendedor (`/api/v1/admin/merchants/{merchantId}/catalog/csv`) con resiliencia a formatos regionales de Excel en Argentina, parseo estricto de moneda, validación transaccional todo-o-nada con reporte detallado por fila (`HTTP 422`) y modos de suma o sobreescritura de stock.

## ADDED Requirements

### Requirement: Excel-Compatible UTF-8 with BOM CSV Export per Merchant
El sistema MUST exponer `GET /api/v1/admin/merchants/{merchantId}/catalog/csv` (`ROLE_ADMIN`) exportando los productos activos del emprendedor en la tienda en formato CSV `UTF-8` precedido por los bytes de **UTF-8 BOM** (`0xEF, 0xBB, 0xBF`) y con las columnas `Código,Detalle,Cantidad,Precio Unitario,Categoría`.

#### Scenario: Exportacion CSV de catalogo de un emprendedor con UTF-8 BOM
- **WHEN** un administrador solicita `GET /api/v1/admin/merchants/{merchantId}/catalog/csv`
- **THEN** el sistema responde `HTTP 200 OK` con `Content-Type: text/csv; charset=UTF-8`, los primeros 3 bytes son `0xEF 0xBB 0xBF`, la cabecera contiene `Código,Detalle,Cantidad,Precio Unitario,Categoría` y se listan los productos del emprendedor

### Requirement: Regional-Resilient CSV Parsing and Strict Argentine Price Normalization
En `POST /api/v1/admin/merchants/{merchantId}/catalog/csv`, el motor MUST remover UTF-8 BOM, decodificar en UTF-8 estricto con fallback automático a `Windows-1252`, autodetectar el delimitador (`;` vs `,`), ignorar filas vacías y normalizar precios argentinos (`$ 12.500`, `12.500,50`, `12500,50`, `12500.50`, `12500`), interpretando todo punto seguido de exactamente 3 dígitos sin coma como separador de miles (`12500.00`) y jamás como decimal.

#### Scenario: Parseo de archivo CSV en Windows-1252 delimitado por punto y coma con precios argentinos
- **WHEN** se importa un archivo CSV codificado en `Windows-1252` con delimitador `;`, tildes en `"Cerámica"` y precios con formato `"$ 12.500"`, `"12.500,50"`, `"12500,50"` y `"12500.50"`
- **THEN** el motor decodifica correctamente los caracteres con tilde y convierte los cuatro precios a `12500.00`, `12500.50`, `12500.50` y `12500.50` respectivamente

### Requirement: Strict Category Matching, Intra-File Duplicate Detection and Cross-Merchant Collision Check
Durante la validación del CSV, el motor MUST normalizar cada `Código` con el `sku_prefix` del emprendedor y registrar un error de fila si: (a) el mismo SKU normalizado aparece repetido dentro del archivo CSV, (b) el SKU normalizado ya existe en la tienda para otro `merchant_id`, o (c) la columna opcional `Categoría` trae un valor no vacío que no coincide case-insensitive con ninguna categoría existente de la tienda (sin autocrear categorías).

#### Scenario: Rechazo de fila con categoria inexistente en la tienda
- **WHEN** una fila del CSV especifica `Categoría = "Joyería Astral"` y dicha categoría no existe en la tienda
- **THEN** el motor registra un error de validación para esa fila en la columna `"Categoría"` y no crea ninguna categoría nueva

#### Scenario: Rechazo por SKU repetido dentro del mismo archivo CSV
- **WHEN** la fila 2 contiene `Código = "C1"` y la fila 5 contiene `Código = "T3-C1"` para el emprendedor con prefijo `"T3"`
- **THEN** ambas normalizan a `"T3-C1"` y el motor registra un error en la fila 5 indicando que el SKU `"T3-C1"` está duplicado dentro del archivo (visto previamente en la fila 2)

### Requirement: All-or-Nothing Transactional CSV Import with HTTP 422 Row Errors and Overwrite Modes
La importación CSV MUST validar todas las filas en una transacción todo-o-nada (`@Transactional`): si hay errores, MUST hacer rollback y devolver `HTTP 422 Unprocessable Entity` con `rowErrors: [{ row, column, value, message }]`. Si no hay errores, MUST hacer UPSERT por `(store_id, sku)` sumando `Cantidad` al stock cuando `overwriteMode = false` (default) o pisando `stock_available = Cantidad` sin tocar `stock_reserved` cuando `overwriteMode = true`.

#### Scenario: Rollback total con HTTP 422 cuando una fila del CSV es invalida
- **WHEN** se importa un CSV de 10 filas donde 9 filas son válidas y la fila 8 tiene `Cantidad = -3` o `Precio Unitario = "abc"`
- **THEN** el sistema no crea ni actualiza ningún producto en la base de datos y responde `HTTP 422 Unprocessable Entity` con `rowErrors` detallando el error de la fila 8

#### Scenario: UPSERT en modo suma por defecto (overwriteMode=false)
- **WHEN** el producto `"T3-C1"` ya existe con `stock_available = 4`, `initial_quantity = 4`, `unit_price = 10000.00` y se importa un CSV con `overwriteMode = false` donde `"C1"` trae `Cantidad = 3` y `Precio Unitario = "$ 12.500"`
- **THEN** el producto `"T3-C1"` queda con `stock_available = 7`, `initial_quantity = 7` y `unit_price = 12500.00`

#### Scenario: UPSERT en modo sobreescritura (overwriteMode=true) preservando stock_reserved
- **WHEN** el producto `"T3-C1"` ya existe con `stock_available = 4`, `stock_reserved = 2` y se importa un CSV con `overwriteMode = true` donde `"T3-C1"` trae `Cantidad = 10`
- **THEN** el producto `"T3-C1"` queda con `stock_available = 10` y mantiene `stock_reserved = 2` intacto
