# Technical Design: Spec 0 — Core Foundation, Multi-Tenant Schema, JWT Auth & Operational Mode

## Context

El proyecto **Las Mili y Una** requiere una plataforma unificada de punto de venta físico (POS), e-commerce multi-marca, reservas de Instagram Live y liquidación por cuenta corriente para emprendedores. Actualmente `/backend` contiene un proyecto Gradle con **Spring Boot 4.1.2**, **Java 21** y paquete base `com.miliuna.api`, pero carece de las capas de persistencia, migraciones, seguridad y manejo de modo operativo.

Este diseño establece las decisiones técnicas cerradas para el **Spec 0** que servirán de base inmutable para todos los módulos posteriores.

## Goals / Non-Goals

**Goals:**
- Configurar el stack completo sobre **Spring Boot 4.1.2** y **Java 21** manteniendo el paquete raíz `com.miliuna.api` organizado por features (`common`, `auth`, `store`, `merchant`, `catalog`, `order`, `ledger`).
- Definir e implementar `V1__init_core_schema.sql` con Flyway sobre PostgreSQL 16 incluyendo multi-tenancy lógico (`store_id`), concurrencia optimista (`version`), `CHECK` constraints defensivos e índices compuestos liderados por `store_id`.
- Mapear las 10 entidades JPA fundacionales con `@Getter`, `@Setter`, `@NoArgsConstructor`, tipos `UUID`, `BigDecimal` (`NUMERIC(12,2)`), `Instant` (`TIMESTAMPTZ`) y `@JdbcTypeCode(SqlTypes.JSON)` para `JSONB`, verificadas con `ddl-auto=validate` y `open-in-view=false`.
- Implementar resolución de tenant (`StoreContextResolver`) sin exponer `store_id` ni `slug` en las URLs.
- Implementar autenticación JWT stateless (`POST /api/v1/auth/login`) usando `spring-boot-starter-oauth2-resource-server` (Nimbus HMAC-SHA256) con TTL por defecto de 12 horas.
- Implementar `GET /api/v1/public/store/status`, `PATCH /api/v1/admin/store/operational-mode`, la anotación `@RequireOnlineStoreOpen` + `StoreOperationalModeInterceptor` (`HTTP 423 Locked` con `ProblemDetail` RFC 7807 en español) y el `DataSeeder` idempotente.
- Garantizar pruebas de integración reproducibles con **Testcontainers (`postgres:16-alpine`)** y `spring-security-test`.

**Non-Goals:**
- CRUD de catálogo, carga de productos o aprobación de imágenes (Specs posteriores).
- Flujo de carrito/checkout web, integración MercadoPago o reservas de IG Live (Specs posteriores).
- Operación de caja POS o asientos contables de liquidaciones (Specs posteriores; en Spec 0 solo se crean sus tablas y entidades base).

## Decisions

### 1. Stack y Compatibilidad con Spring Boot 4.1.2
- **Decisión**: Mantener `org.springframework.boot` `4.1.2` y Java 21 en `backend/build.gradle.kts`.
- **Dependencias clave**:
  - `org.springframework.boot:spring-boot-starter-web` (o `spring-boot-starter-webmvc` según resolución del BOM de Boot 4.1.2; el starter estándar `spring-boot-starter-web` está soportado y provee Tomcat + Spring MVC + ProblemDetail).
  - `org.springframework.boot:spring-boot-starter-validation`
  - `org.springframework.boot:spring-boot-starter-data-jpa`
  - `org.springframework.boot:spring-boot-starter-security`
  - `org.springframework.boot:spring-boot-starter-oauth2-resource-server`
  - `org.springframework.boot:spring-boot-starter-actuator`
  - `org.springframework.boot:spring-boot-flyway` / `org.flywaydb:flyway-core` + `org.flywaydb:flyway-database-postgresql`
  - `org.postgresql:postgresql` (`runtimeOnly`)
  - `org.projectlombok:lombok` (`compileOnly` / `annotationProcessor` + test equivalents)
  - `org.springdoc:springdoc-openapi-starter-webmvc-ui:3.0.0` (o la versión 2.8.x/3.0.x compatible con Spring Boot 4 / Spring Framework 7; se verificará en compilación y ejecución con `./gradlew test`).
  - Testing: `org.springframework.boot:spring-boot-starter-test`, `org.springframework.boot:spring-boot-testcontainers`, `org.springframework.security:spring-security-test`, `org.testcontainers:postgresql`, `org.testcontainers:junit-jupiter`.
- **Rationale**: Evita degradar el proyecto y aprovecha el soporte nativo de `ProblemDetail`, Hibernate 6/7 JSONB mapping y `@ServiceConnection` con Testcontainers.

### 2. Estructura de Paquetes (`com.miliuna.api`)
```text
com.miliuna.api
├── ApiApplication.java
├── common/
│   ├── config/
│   │   ├── CorsConfig.java
│   │   ├── OpenApiConfig.java
│   │   └── WebMvcConfig.java
│   ├── context/
│   │   └── StoreContextResolver.java
│   ├── exception/
│   │   ├── GlobalExceptionHandler.java
│   │   ├── ResourceNotFoundException.java
│   │   ├── BusinessConflictException.java
│   │   └── StoreWebPausedException.java
│   ├── guard/
│   │   ├── RequireOnlineStoreOpen.java
│   │   └── StoreOperationalModeInterceptor.java
│   └── seed/
│       ├── SeederProperties.java
│       └── DataSeeder.java
├── auth/
│   ├── api/
│   │   ├── AuthController.java
│   │   └── dto/
│   │       ├── LoginRequest.java
│   │       └── LoginResponse.java
│   ├── config/
│   │   ├── SecurityConfig.java
│   │   └── JwtProperties.java
│   ├── domain/
│   │   ├── User.java
│   │   ├── UserRole.java
│   │   └── UserRepository.java
│   └── service/
│       ├── AuthService.java
│       └── JwtService.java
├── store/
│   ├── api/
│   │   ├── PublicStoreController.java
│   │   ├── AdminStoreController.java
│   │   └── dto/
│   │       ├── StoreStatusResponse.java
│   │       └── UpdateOperationalModeRequest.java
│   ├── domain/
│   │   ├── Store.java
│   │   ├── OperationalMode.java
│   │   ├── StoreRepository.java
│   │   ├── ShippingZone.java
│   │   └── ShippingZoneRepository.java
│   └── service/
│       └── StoreService.java
├── merchant/
│   └── domain/
│       ├── Merchant.java
│       ├── MerchantRepository.java
│       ├── StoreMerchant.java
│       ├── PlanTier.java
│       └── StoreMerchantRepository.java
├── catalog/
│   └── domain/
│       ├── Category.java
│       ├── CategoryRepository.java
│       ├── Product.java
│       ├── ChannelVisibility.java
│       ├── ImageStatus.java
│       └── ProductRepository.java
├── order/
│   └── domain/
│       ├── Order.java
│       ├── OrderChannel.java
│       ├── OrderStatus.java
│       ├── PaymentMethod.java
│       ├── FulfillmentType.java
│       ├── OrderRepository.java
│       ├── OrderItem.java
│       └── OrderItemRepository.java
└── ledger/
    └── domain/
        ├── MerchantLedgerEntry.java
        ├── LedgerEntryType.java
        └── MerchantLedgerEntryRepository.java
```

### 3. Diseño de Base de Datos (`V1__init_core_schema.sql`) y Entidades JPA
- **Multi-Tenancy Lógico ("Caballo de Troya")**:
  - `stores` actúa como raíz del tenant.
  - `users` incluye `default_store_id UUID REFERENCES stores(id)` (nullable) para vincular al usuario `ADMIN` directamente con su tienda principal y poblar el claim `store_id` del JWT en el login.
  - Todas las tablas operativas (`store_merchants`, `categories`, `products`, `shipping_zones`, `orders`, `merchant_ledger_entries`) tienen `store_id UUID NOT NULL REFERENCES stores(id)`.
- **Unicidad por Tienda**:
  - `store_merchants`: `UNIQUE (store_id, merchant_id)`
  - `categories`: `UNIQUE (store_id, slug)`
  - `products`: `UNIQUE (store_id, sku)`
  - `orders`: `UNIQUE (store_id, order_number)` (evita colisiones de numeración entre distintas tiendas).
- **Concurrencia e Integridad Defensiva**:
  - En `products`:
    - `version BIGINT NOT NULL DEFAULT 0` mapeado con `@Version private Long version;` en `Product.java`.
    - `CONSTRAINT chk_products_stock CHECK (stock_available >= 0 AND stock_reserved >= 0 AND initial_quantity >= 0)`
    - `CONSTRAINT chk_products_price CHECK (unit_price >= 0)`
  - En `merchant_ledger_entries`:
    - `CONSTRAINT chk_ledger_amount_nonzero CHECK (amount <> 0)` (`SALE_CREDIT > 0`, `PAYOUT_DEBIT < 0`).
- **Tipos de Datos y Convenciones JPA**:
  - Todos los timestamps son `TIMESTAMPTZ NOT NULL DEFAULT NOW()` (más `reservation_expires_at TIMESTAMPTZ` nullable en `orders`), mapeados a `java.time.Instant`.
  - Columnas `JSONB` (`stores.settings`, `orders.shipping_address`) mapeadas con `@JdbcTypeCode(SqlTypes.JSON)` a `Map<String, Object>`.
  - Entidades anotadas con `@Getter`, `@Setter`, `@NoArgsConstructor` (sin `@Data` para evitar problemas de `equals`/`hashCode`/`toString` con proxies lazy de Hibernate).

### 4. Resolución de Contexto de Tienda (`StoreContextResolver`)
- **Rutas públicas (`/api/v1/public/**`)**:
  - `StoreContextResolver.resolvePublicStore(HttpServletRequest request)`:
    1. Lee el header `X-Store-Slug`.
    2. Si es nulo o en blanco, usa `app.default-store-slug` (`las-mili-y-una`).
    3. Consulta `storeRepository.findBySlug(slug)` o lanza `ResourceNotFoundException("No se encontró la tienda con slug: " + slug)`.
- **Rutas administrativas (`/api/v1/admin/**`)**:
  - `StoreContextResolver.resolveAdminStoreId()` / `resolveAdminStore()`:
    1. Obtiene `Authentication` del `SecurityContextHolder` y verifica que el principal sea un `Jwt`.
    2. Extrae el claim `store_id` y lo convierte a `UUID` (si falta o es inválido, lanza `AccessDeniedException` / `BadCredentialsException`).
    3. Nunca lee `X-Store-Slug` en rutas admin, impidiendo ataques de cross-tenant spoofing por header.

### 5. Autenticación JWT con Nimbus (`oauth2-resource-server`)
- **Configuración Simétrica HMAC-SHA256**:
  - `app.security.jwt.secret`: clave secreta de al menos 32 bytes (256 bits) parametrizada por variable de entorno (`JWT_SECRET`).
  - `app.security.jwt.expiration`: `Duration` con default `12h` (`PT12H`).
  - Bean `JwtEncoder`: `NimbusJwtEncoder(new ImmutableSecret<>(secretKey))` con algoritmo `MacAlgorithm.HS256`.
  - Bean `JwtDecoder`: `NimbusJwtDecoder.withSecretKey(secretKey).macAlgorithm(MacAlgorithm.HS256).build()`.
  - Bean `JwtAuthenticationConverter`: extrae el claim `role` (ej. `"ADMIN"`) y lo convierte en `SimpleGrantedAuthority("ROLE_" + role)`.
- **Flujo de `POST /api/v1/auth/login`**:
  1. `AuthService` busca el usuario por `email` (case-insensitive / trimmed), verifica `user.isActive()` y compara `password` contra `user.getPasswordHash()` mediante `BCryptPasswordEncoder.matches(...)`.
  2. Si falla cualquier validación, lanza `BadCredentialsException("Credenciales inválidas")` -> `GlobalExceptionHandler` responde `401 Unauthorized` con `ProblemDetail` RFC 7807 en español.
  3. Resuelve `storeId`: usa `user.getDefaultStoreId()`; si es `null`, hace fallback al ID de la tienda con `app.default-store-slug`.
  4. Genera el token con `JwtService` incluyendo `sub`, `email`, `role` y `store_id` y devuelve `LoginResponse(accessToken, "Bearer", expiresInSeconds, userId, email, role, storeId)`.

### 6. Modo Operativo y Guard `@RequireOnlineStoreOpen`
- **Flujo de Bloqueo (`HTTP 423 Locked`)**:
  - `@RequireOnlineStoreOpen` se puede colocar a nivel método o clase en futuros controladores públicos de reserva/checkout (y en un endpoint o controlador de prueba para validar el interceptor en Spec 0).
  - `StoreOperationalModeInterceptor` implementa `HandlerInterceptor.preHandle(...)`:
    1. Verifica si el `handler` es un `HandlerMethod`.
    2. Comprueba si el método o su clase declarante posee `@RequireOnlineStoreOpen`.
    3. Si no posee la anotación, retorna `true` sin consultar la base de datos.
    4. Si posee la anotación, invoca `storeContextResolver.resolvePublicStore(request)`.
    5. Si `store.getOperationalMode() == OperationalMode.POS_OPEN_WEB_PAUSED`, lanza `StoreWebPausedException`.
- **Traducción a RFC 7807**:
  - `GlobalExceptionHandler` captura `StoreWebPausedException` y construye un `ProblemDetail` con `HttpStatus.LOCKED` (423):
    - `title`: `"Tienda online pausada temporalmente"`
    - `detail`: `"La tienda online se encuentra pausada mientras atendemos en el local físico. Por favor, intentá nuevamente más tarde."`
    - `property("errorCode", "STORE_WEB_PAUSED")`
    - `property("timestamp", Instant.now())`

## Risks / Trade-offs

- **[Compatibilidad de starters en Spring Boot 4.1.2]** → *Mitigación*: Verificar con `./gradlew dependencies` y `./gradlew test` los artefactos exactos de Flyway y Springdoc en el BOM de Spring Boot 4.1.2, ajustando coordenadas si Boot 4 modularizó algún starter (p. ej. `spring-boot-starter-flyway` vs `flyway-core`).
- **[Consulta a DB en `StoreOperationalModeInterceptor`]** → *Mitigación*: El interceptor solo consulta `stores` cuando el handler tiene `@RequireOnlineStoreOpen` (operaciones de escritura como checkout o reserva), nunca en lecturas de catálogo ni assets. Además, `stores.slug` tiene índice `UNIQUE` y la tabla tiene 1 fila en el MVP.
- **[Docker / Testcontainers requerido para ejecutar `./gradlew test`]** → *Mitigación*: Usar una clase base `AbstractIntegrationTest` con un contenedor singleton `@ServiceConnection` `PostgreSQLContainer<>("postgres:16-alpine")` reutilizado entre todas las clases de test para minimizar el tiempo de arranque.
