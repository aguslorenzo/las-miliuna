# Technical Design: Spec 1 — Catálogo, Inventario (Admin & Público), Motor de Ingesta CSV y `/auth/me`

## Context

El Spec 0 dejó operativo el backend en `/backend` (Java 21, Spring Boot 4.1.2, PostgreSQL 16, Flyway `V1__init_core_schema.sql`, JWT OAuth2 Resource Server, `StoreContextResolver` y `GlobalExceptionHandler` con `ProblemDetail` RFC 7807 en español).
Ver [proposal.md](proposal.md) para la motivación de negocio y alcance funcional del Spec 1.

## Goals / Non-Goals

**Goals:**
- Evolucionar el esquema mediante `V2__add_merchant_sku_prefix_and_product_threshold.sql` manteniendo `ddl-auto=validate` y sin modificar `V1__init_core_schema.sql`.
- Exponer `GET /api/v1/auth/me` verificando estado activo en DB y retornando estado operativo de la tienda.
- Implementar los servicios y controladores administrativos (`ROLE_ADMIN`) para emprendedores (`Merchant` + `StoreMerchant`), categorías (`Category`) y productos/inventario (`Product`), incluyendo `PATCH /api/v1/admin/products/batch` con control de concurrencia optimista (`@Version`).
- Diseñar un motor de ingesta y exportación CSV con `org.apache.commons:commons-csv:1.12.0` que soporte codificación regional (`UTF-8` con BOM / fallback `Windows-1252`), autodetección de delimitador (`;` vs `,`), gramática numérica argentina (`$ 12.500` -> `12500.00`, `12.500,50` -> `12500.50`) y validación transaccional todo-o-nada con errores detallados por fila (`HTTP 422`).
- Implementar los endpoints públicos de catálogo (`/api/v1/public/catalog/**`) con filtrado dinámico mediante JPA `Specification`, visibilidad de productos sin stock (`inStock: false`) y ocultamiento de `imageUrl` cuando `image_status != APPROVED`.

**Non-Goals:**
- Subida binaria de archivos de imagen a S3/Cloudinary (solo se gestiona `imageUrl` como String y la transición de `imageStatus`).
- Carrito de compras, reserva de stock de checkout/IG Live, integración con MercadoPago, POS presencial o asientos en `merchant_ledger_entries` (Specs posteriores).

## Decisions

### 1. Evolución del Esquema en Flyway V2 (`V2__add_merchant_sku_prefix_and_product_threshold.sql`)
- **Decisión**:
  ```sql
  ALTER TABLE store_merchants
      ADD COLUMN sku_prefix VARCHAR(20) NOT NULL,
      ADD COLUMN fee_due_day INTEGER,
      ADD CONSTRAINT uq_store_merchants_store_sku_prefix UNIQUE (store_id, sku_prefix),
      ADD CONSTRAINT chk_store_merchants_fee_due_day CHECK (fee_due_day IS NULL OR (fee_due_day >= 1 AND fee_due_day <= 31));

  ALTER TABLE products
      ADD COLUMN low_stock_threshold INTEGER NOT NULL DEFAULT 2,
      ADD CONSTRAINT chk_products_low_stock_threshold CHECK (low_stock_threshold >= 0);

  CREATE INDEX idx_products_store_public_created
      ON products (store_id, is_active, created_at DESC);
  ```
- **Rationale**:
  - `sku_prefix` y `fee_due_day` viven en `store_merchants` porque cada tienda define el código de estantería/perchero (`T3`, `A12`) y el día de vencimiento de alquiler de espacio para ese emprendedor, garantizando `UNIQUE (store_id, sku_prefix)` a nivel motor PostgreSQL.
  - En tests existentes del Spec 0 (`SchemaConstraintsAndConcurrencyIntegrationTest`), se inserta `Merchant` pero no `StoreMerchant`, por lo que `sku_prefix NOT NULL` en `store_merchants` no rompe ningún test previo y `products.low_stock_threshold` tiene `DEFAULT 2`.
- **Alternativas consideradas**: Colocar `sku_prefix` en `merchants`; descartado porque impediría la restricción única por tienda `(store_id, sku_prefix)` en el modelo multi-tenant.

### 2. Normalización Idempotente de Prefijo y SKU (`SkuNormalizer`)
- **Decisión**: Crear un componente/utilidad pura `SkuNormalizer`:
  1. `normalizePrefix(String rawPrefix)`:
     - Remueve espacios extremos y guiones finales (`rawPrefix.trim().toUpperCase().replaceAll("-+$", "")`).
     - Valida contra `^[A-Z0-9]{1,20}$`; si no cumple, lanza validación `400 Bad Request`.
  2. `normalizeProductSku(String merchantSkuPrefix, String rawSku)`:
     - Toma `rawSku.trim().toUpperCase().replaceAll("\\s+", "-")`.
     - Prefijo esperado: `String expectedHead = merchantSkuPrefix + "-";`.
     - Si el código ya empieza con `expectedHead` (y tiene al menos un carácter después del guion), lo devuelve tal cual.
     - En caso contrario, devuelve `expectedHead + cleanedCode`.
- **Rationale**: Garantiza que si un emprendedor sube `C1` en un CSV, se guarde `T3-C1`; si luego Milagros exporta el CSV (que sale con `T3-C1`) y lo vuelve a importar, `normalizeProductSku("T3", "T3-C1")` devuelve `T3-C1` sin duplicar prefijos.

### 3. Arquitectura del Motor CSV (`Apache Commons CSV 1.12.0`)
- **Decisión**: Agregar `implementation("org.apache.commons:commons-csv:1.12.0")` y estructurar el procesamiento en `com.miliuna.api.catalog.csv`:
  ```text
  +-------------------------------------------------------------------------+
  |                    PIPELINE DE IMPORTACION CSV                          |
  +-------------------------------------------------------------------------+
  | 1. Bytes raw (MultipartFile.getBytes())                                 |
  |    - Si inicia con EF BB BF (UTF-8 BOM), desplazar offset 3 bytes.      |
  |    - Decodificar con CharsetDecoder UTF-8 (CodingErrorAction.REPORT).   |
  |    - Si lanza CharacterCodingException -> decodificar con Windows-1252. |
  +-------------------------------------------------------------------------+
                                      |
                                      v
  +-------------------------------------------------------------------------+
  | 2. Autodeteccion de Delimitador y Cabeceras                             |
  |    - Leer primera linea no vacia; contar ';' vs ',' fuera de comillas.  |
  |    - Normalizar nombres de cabecera (lower-case + NFD sin diacriticos): |
  |      "codigo"|"sku", "detalle"|"nombre", "cantidad"|"stock",            |
  |      "precio unitario"|"precio", "categoria" (opcional).                |
  +-------------------------------------------------------------------------+
                                      |
                                      v
  +-------------------------------------------------------------------------+
  | 3. Pasada Completa de Validacion Acumulativa (sin fail-fast)            |
  |    - Ignorar filas donde todas las celdas son vacias/blancas.           |
  |    - Parsear Cantidad (entero >= 0) y Precio Unitario (ArgentinePrice). |
  |    - Normalizar SKU ({PREFIX}-{CODE}) y chequear Map<String, Integer>   |
  |      seenSkusInFile para detectar duplicados dentro del mismo CSV.      |
  |    - Pre-cargar categorias de la tienda y productos existentes por SKU: |
  |      * Si Categoría no vacia y no existe en tienda -> rowError.         |
  |      * Si SKU existe en tienda con otro merchantId -> rowError.         |
  +-------------------------------------------------------------------------+
                                      |
                         +------------+------------+
                         |                         |
                [rowErrors != empty]      [rowErrors == empty]
                         |                         |
                         v                         v
          Lanza CsvValidationException     Ejecuta UPSERT en batch
          -> HTTP 422 ProblemDetail        - overwriteMode=false: suma stock
             con propiedad "rowErrors"     - overwriteMode=true: pisa stock
                                             preservando stock_reserved
  ```
- **Algoritmo exacto de `ArgentinePriceParser`**:
  1. Limpiar prefijos/símbolos: remover `$`, `ARS`, espacios y NBSP (`\u00A0`).
  2. Si queda vacío o tiene signo `-` -> error `"El precio unitario debe ser un número válido mayor o igual a 0"`.
  3. Caso A (contiene `.` y `,`):
     - Validar que la coma aparezca después del último punto (ej. `12.500,50`).
     - Remover todos los `.` y reemplazar `,` por `.`.
  4. Caso B (contiene solo `,`):
     - Si hay más de una coma -> inválido.
     - Reemplazar `,` por `.` (ej. `12500,50` -> `12500.50`).
  5. Caso C (contiene solo `.`):
     - Si coincide con el patrón de miles argentino `^\d{1,3}(\.\d{3})+$` (un punto o varios puntos donde cada punto está seguido de **exactamente 3 dígitos**, ej. `12.500` o `1.250.000`), remover todos los puntos (`12500` / `1250000`).
     - Si contiene un único punto seguido de 1 o 2 dígitos (`^\d+\.\d{1,2}$`, ej. `12500.50` o `12500.5`), conservar el punto como separador decimal.
     - Cualquier otro patrón con puntos -> inválido.
  6. Convertir a `BigDecimal` y escalar a 2 decimales (`RoundingMode.HALF_UP`), verificando `compareTo(BigDecimal.ZERO) >= 0` y precisión máxima `NUMERIC(12,2)`.

### 4. Consultas Dinámicas (`JpaSpecificationExecutor`) y Reglas del Catálogo Público
- **Decisión**:
  - `ProductRepository` extiende `JpaRepository<Product, UUID>, JpaSpecificationExecutor<Product>`.
  - Crear `ProductSpecifications` con dos builders separados:
    1. `forAdminFilter(UUID storeId, UUID merchantId, UUID categoryId, Boolean isActive, String q)`: filtra siempre por `storeId`, opcionalmente por `merchantId`, `categoryId`, `isActive`, y si `q` no es blanco aplica `LOWER(name) LIKE %q% OR LOWER(sku) LIKE %q%`.
    2. `forPublicCatalog(UUID storeId, Collection<UUID> activeStoreMerchantIds, List<UUID> filterMerchantIds, UUID resolvedCategoryId, String q, boolean onlyInStock)`:
       - Filtra `storeId`, `active = true`, `channelVisibility IN (BOTH, WEB_ONLY)` y `merchantId IN activeStoreMerchantIds`.
       - Si `filterMerchantIds` viene informado, intersecta con `activeStoreMerchantIds`.
       - Si `categorySlug` viene informado, resuelve la categoría activa de la tienda (si el `categorySlug` o `categoryId` no existe o está inactivo, retorna página vacía).
       - Si `onlyInStock == true`, agrega `stockAvailable > 0`.
  - **Mapeo de Sort en Catálogo Público**:
    - Soportar `price,asc` / `unitPrice,asc` -> `Sort.by(ASC, "unitPrice")`, `price,desc` / `unitPrice,desc` -> `Sort.by(DESC, "unitPrice")`, y `createdAt,desc` (default) -> `Sort.by(DESC, "createdAt")`.
  - **Gating de `imageUrl` en DTO Público**:
    - En `PublicProductResponse.from(Product p, ...)`:
      `String publicImageUrl = (p.getImageStatus() == ImageStatus.APPROVED) ? p.getImageUrl() : null;`

### 5. Estructura de Paquetes Nuevos y Modificados
```text
com.miliuna.api
├── auth/
│   ├── api/
│   │   ├── AuthController.java              # + GET /api/v1/auth/me
│   │   └── dto/
│   │       └── CurrentUserResponse.java     # userId, email, role, storeId, storeName, storeSlug, operationalMode
│   └── service/
│       └── AuthService.java                 # + getCurrentUser(Jwt jwt)
├── common/
│   └── exception/
│       ├── CsvValidationException.java      # Contiene List<CsvRowError> -> HTTP 422
│       ├── CsvRowError.java                 # record(int row, String column, String value, String message)
│       └── GlobalExceptionHandler.java      # + @ExceptionHandler(CsvValidationException.class) -> 422 ProblemDetail
├── merchant/
│   ├── api/
│   │   ├── AdminMerchantController.java     # CRUD /api/v1/admin/merchants
│   │   └── dto/
│   │       ├── CreateMerchantRequest.java
│   │       ├── UpdateMerchantRequest.java
│   │       └── AdminMerchantResponse.java
│   ├── domain/
│   │   ├── StoreMerchant.java               # + skuPrefix, + feeDueDay
│   │   └── StoreMerchantRepository.java     # + existsByStoreIdAndSkuPrefix..., findByStoreId...
│   └── service/
│       └── AdminMerchantService.java
└── catalog/
    ├── api/
    │   ├── AdminCategoryController.java     # CRUD /api/v1/admin/categories
    │   ├── AdminProductController.java      # CRUD + /batch + GET paginado /api/v1/admin/products
    │   ├── AdminMerchantCsvController.java  # GET & POST /api/v1/admin/merchants/{merchantId}/catalog/csv
    │   ├── PublicCatalogController.java     # GET /api/v1/public/catalog/{products,products/{id},categories,merchants}
    │   └── dto/
    │       ├── CategoryRequests / Responses
    │       ├── ProductRequests / BatchUpdateProductsRequest / AdminProductResponse
    │       ├── CsvImportSummaryResponse.java
    │       ├── PublicProductResponse.java
    │       ├── PublicCategoryResponse.java
    │       └── PublicMerchantResponse.java
    ├── csv/
    │   ├── ArgentinePriceParser.java
    │   ├── SkuNormalizer.java
    │   └── MerchantCatalogCsvService.java
    ├── domain/
    │   ├── Product.java                     # + lowStockThreshold
    │   ├── ProductRepository.java           # + JpaSpecificationExecutor<Product>
    │   ├── ProductSpecifications.java
    │   ├── StockSemaphore.java              # GREEN, YELLOW, RED
    │   └── CategoryRepository.java          # + findByStoreIdOrderByNameAsc
    └── service/
        ├── AdminCategoryService.java
        ├── AdminProductService.java
        └── PublicCatalogService.java
```

## Risks / Trade-offs

- **[Ambigüedad entre `12.500` (doce mil quinientos) y `12.500` (doce con quinientos milésimos)]** → *Mitigación*: En comercio minorista en Argentina (ARS) no se utilizan milésimos de peso; un punto seguido de exactamente 3 dígitos sin coma siempre representa miles (`12500.00`). Esta regla queda explícitamente codificada y cubierta con tests unitarios.
- **[Consultas N+1 al armar respuestas de productos con nombre de emprendedor y nombre de categoría]** → *Mitigación*: Al transformar una página de `Product` (máximo 20-50 ítems) a DTOs en `AdminProductService` y `PublicCatalogService`, hacer un batch fetch en memoria por `Set<UUID> merchantIds` y `Set<UUID> categoryIds` (2 queries `findAllById` por página en vez de N queries individuales), manteniendo las entidades JPA desacopladas por UUID tal como fueron diseñadas en el Spec 0.
- **[Archivos CSV grandes en memoria]** → *Mitigación*: Los catálogos por emprendedor tienen entre 20 y 2.000 productos (< 500 KB). Cargar el `byte[]` del `MultipartFile` para detectar UTF-8 vs Windows-1252 es instantáneo y seguro dentro del límite estándar de Spring Multipart (1MB-10MB).

## Migration Plan

1. Al iniciar la aplicación, Flyway detecta y aplica automáticamente `V2__add_merchant_sku_prefix_and_product_threshold.sql` después de `V1`.
2. Hibernate valida las columnas nuevas en `StoreMerchant` y `Product` (`ddl-auto=validate`).
3. No se requieren scripts manuales de backfill porque `store_merchants` y `products` nacen sin datos de producción previos al Spec 1, y `products.low_stock_threshold` posee `DEFAULT 2`.
