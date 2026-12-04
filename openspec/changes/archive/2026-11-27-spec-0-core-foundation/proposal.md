# Proposal: Spec 0 — Core Foundation, Multi-Tenant Schema (Flyway), JWT Auth & Operational Mode

## Why

El directorio `/backend` cuenta únicamente con un esqueleto inicial de Spring Boot 4.1.2 y Java 21 sin dependencias web, persistencia, migraciones ni seguridad. Para construir los módulos de negocio de **Las Mili y Una** (POS físico, catálogo multi-marca, reservas de IG Live, checkout web y cuenta corriente de emprendedores), necesitamos establecer primero los cimientos arquitectónicos:
1. Un esquema relacional PostgreSQL 16 versionado con **Flyway** (`V1__init_core_schema.sql`) diseñado como multi-tenant lógico desde el día 1 (`store_id` en todas las tablas operativas) con controles de integridad y concurrencia (`@Version` y `CHECK` constraints defensivos).
2. Un mecanismo limpio de **resolución de tenant (`store_id`)** que no exponga identificadores en las rutas públicas ni administrativas.
3. Autenticación **JWT Bearer stateless** (`POST /api/v1/auth/login`) basada en `spring-boot-starter-oauth2-resource-server` (HMAC-SHA256 con Nimbus) con TTL extendido (12h por defecto) para operación continua de caja POS.
4. El control de **Modo Operativo** (`ONLINE_OPEN` vs `POS_OPEN_WEB_PAUSED`) y el guard declarativo `@RequireOnlineStoreOpen` para evitar la "carrera analógica" (venta simultánea del último stock en el local físico y en la web) devolviendo `HTTP 423 Locked` con `ProblemDetail` (RFC 7807) en español.

## What Changes

- **Infraestructura y Dependencias (`/backend`)**:
  - Configuración de `backend/build.gradle.kts` manteniendo **Spring Boot 4.1.2** y **Java 21** sobre el paquete raíz `com.miliuna.api`.
  - Adición de starters compatibles con Boot 4: Web/WebMVC, Validation, Data JPA, Flyway + `flyway-database-postgresql`, PostgreSQL driver, Security, OAuth2 Resource Server (Nimbus JWT), Actuator, Lombok (`@Getter`, `@Setter`, `@NoArgsConstructor`) y `springdoc-openapi`.
  - Adición de `backend/docker-compose.yml` con PostgreSQL 16 (`postgres:16-alpine`) para desarrollo local y configuración de tests de integración estrictamente con **Testcontainers (`postgres:16-alpine`)** y `spring-security-test` (sin H2).
- **Migración Base Flyway (`V1__init_core_schema.sql`) y Modelo de Dominio JPA**:
  - Creación de las tablas fundacionales: `stores`, `users` (con `default_store_id`), `merchants`, `store_merchants`, `categories`, `products` (con `version BIGINT` para optimistic locking y `CHECK` constraints de stock/precio no negativos), `shipping_zones`, `orders` (`UNIQUE (store_id, order_number)`), `order_items` y `merchant_ledger_entries` (`CHECK (amount <> 0)`).
  - Uso de `TIMESTAMPTZ NOT NULL DEFAULT NOW()` en todas las columnas temporales (mapeadas a `java.time.Instant`) e índices compuestos liderados por `store_id` más índice parcial `idx_orders_pending_expiration`.
  - Entidades JPA y repositorios organizados por feature (`common`, `auth`, `store`, `merchant`, `catalog`, `order`, `ledger`) con `spring.jpa.hibernate.ddl-auto=validate` y `spring.jpa.open-in-view=false`.
- **Resolución de Tenant (`store_id`) y Seguridad Stateless**:
  - `StoreContextResolver`: resuelve el tenant en `/api/v1/public/**` mediante el header opcional `X-Store-Slug` (con fallback a `app.default-store-slug=las-mili-y-una`) y en `/api/v1/admin/**` exclusivamente desde el claim `store_id` del JWT autenticado.
  - `POST /api/v1/auth/login`: autentica email/password con `BCryptPasswordEncoder` y emite un JWT HMAC-SHA256 con claims `sub`, `email`, `role` y `store_id`. Errores devuelven `401 Unauthorized` con `ProblemDetail` en español (`"Credenciales inválidas"`).
  - Configuración CORS parametrizada por `app.cors.allowed-origins`.
- **Modo Operativo, Guard `@RequireOnlineStoreOpen` y DataSeeder**:
  - `GET /api/v1/public/store/status`: expone estado operativo actual de la tienda (`ONLINE_OPEN` / `POS_OPEN_WEB_PAUSED`), nombre y slug.
  - `PATCH /api/v1/admin/store/operational-mode`: endpoint protegido (`ROLE_ADMIN`) para alternar el modo operativo de la tienda del administrador autenticado.
  - `@RequireOnlineStoreOpen` + `StoreOperationalModeInterceptor`: intercepta endpoints públicos mutables de carrito/checkout/reservas y lanza `StoreWebPausedException` cuando la tienda está en `POS_OPEN_WEB_PAUSED`, traducida por `GlobalExceptionHandler` a **HTTP 423 Locked** (`ProblemDetail` RFC 7807 en español).
  - `DataSeeder` (`ApplicationRunner` condicional con `app.seeder.enabled`, idempotente): inicializa la tienda `"Las Mili y Una"` (`slug: las-mili-y-una`) y el usuario Admin inicial vinculado a dicha tienda.

## Capabilities

### New Capabilities
- `core-database-schema`: Esquema relacional multi-tenant lógico en PostgreSQL 16 gestionado por Flyway (`V1__init_core_schema.sql`), entidades JPA con validación estricta (`ddl-auto=validate`), control de concurrencia optimista (`@Version`), constraints defensivos y `DataSeeder` idempotente.
- `auth-and-tenant-context`: Autenticación stateless mediante JWT (`POST /api/v1/auth/login`) con Nimbus `JwtEncoder`/`JwtDecoder` (HMAC-SHA256), control de acceso por roles (`ROLE_ADMIN`, `ROLE_MERCHANT`), CORS configurable y resolución transparente de `store_id` (`StoreContextResolver`) para rutas públicas y administrativas.
- `store-operational-mode`: Consulta pública de estado de tienda (`GET /api/v1/public/store/status`), cambio administrativo de modo operativo (`PATCH /api/v1/admin/store/operational-mode`), guard declarativo `@RequireOnlineStoreOpen` con respuesta `HTTP 423 Locked` y manejo estandarizado de errores con `ProblemDetail` (RFC 7807) en español.

### Modified Capabilities
- *(Ninguna — es la especificación fundacional del proyecto).*

## Impact

- **Backend (`/backend`)**:
  - Modificación de `backend/build.gradle.kts` y `backend/src/main/resources/application.yaml`.
  - Nuevo `backend/docker-compose.yml` para PostgreSQL 16 local.
  - Nueva migración `backend/src/main/resources/db/migration/V1__init_core_schema.sql`.
  - Nuevos paquetes bajo `com.miliuna.api`: `common`, `auth`, `store`, `merchant`, `catalog`, `order`, `ledger`.
  - Suite de pruebas de integración con Testcontainers (`postgres:16-alpine`) verificando migración Flyway, login JWT, cambio de modo operativo y bloqueo `423 Locked`.
- **Contratos API**:
  - `POST /api/v1/auth/login`
  - `GET /api/v1/public/store/status`
  - `PATCH /api/v1/admin/store/operational-mode`
