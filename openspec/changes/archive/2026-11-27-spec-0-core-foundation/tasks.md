# Tasks: Spec 0 — Core Foundation, Multi-Tenant Schema (Flyway), JWT Auth & Operational Mode

## 1. Infraestructura, Dependencias y Configuración Base

- [x] 1.1 Actualizar `backend/build.gradle.kts` manteniendo Spring Boot `4.1.2` y Java `21`, agregando dependencias de Web/WebMVC, Validation, Data JPA, Flyway + `flyway-database-postgresql`, PostgreSQL driver, Security, OAuth2 Resource Server (Nimbus JWT), Actuator, Lombok, `springdoc-openapi`, `spring-security-test` y Testcontainers (`testcontainers-postgresql`, `testcontainers-junit-jupiter`).
- [x] 1.2 Crear `backend/docker-compose.yml` con servicio `postgres:16-alpine`, credenciales locales, puerto `5432`, healthcheck y volumen persistente para desarrollo local.
- [x] 1.3 Configurar `backend/src/main/resources/application.yaml` con propiedades de DataSource, Flyway, JPA (`ddl-auto: validate`, `open-in-view: false`), JWT (`app.security.jwt.secret`, `app.security.jwt.expiration: 12h`), CORS (`app.cors.allowed-origins`), tenant default (`app.default-store-slug: las-mili-y-una`) y `DataSeeder` (`app.seeder.*`).

## 2. Migración Flyway V1 y Modelo de Dominio Multi-Tenant (JPA)

- [x] 2.1 Crear `backend/src/main/resources/db/migration/V1__init_core_schema.sql` con las 10 tablas fundacionales (`stores`, `users` con `default_store_id`, `merchants`, `store_merchants`, `categories`, `products` con `version` y `CHECK` constraints de stock/precio, `shipping_zones`, `orders` con `UNIQUE (store_id, order_number)`, `order_items`, `merchant_ledger_entries` con `CHECK (amount <> 0)`), timestamps `TIMESTAMPTZ NOT NULL DEFAULT NOW()` y todos los índices compuestos más `idx_orders_pending_expiration`.
- [x] 2.2 Implementar enums, entidades JPA (`@Getter`, `@Setter`, `@NoArgsConstructor`) y repositorios en `store/domain` (`Store`, `OperationalMode`, `StoreRepository`, `ShippingZone`, `ShippingZoneRepository`) y `auth/domain` (`User`, `UserRole`, `UserRepository`).
- [x] 2.3 Implementar enums, entidades JPA y repositorios en `merchant/domain` (`Merchant`, `MerchantRepository`, `StoreMerchant`, `PlanTier`, `StoreMerchantRepository`) y `catalog/domain` (`Category`, `CategoryRepository`, `Product` con `@Version Long version`, `ChannelVisibility`, `ImageStatus`, `ProductRepository`).
- [x] 2.4 Implementar enums, entidades JPA y repositorios en `order/domain` (`Order`, `OrderChannel`, `OrderStatus`, `PaymentMethod`, `FulfillmentType`, `OrderRepository`, `OrderItem`, `OrderItemRepository`) y `ledger/domain` (`MerchantLedgerEntry`, `LedgerEntryType`, `MerchantLedgerEntryRepository`).

## 3. Manejo de Excepciones (RFC 7807), Resolución de Tenant y DataSeeder

- [x] 3.1 Implementar las excepciones de dominio en `common/exception` (`ResourceNotFoundException`, `BusinessConflictException`, `StoreWebPausedException`) y `GlobalExceptionHandler` (`@RestControllerAdvice`) que emite respuestas `ProblemDetail` (RFC 7807) en español para `400`, `401`, `403`, `404`, `409` (incluyendo `ObjectOptimisticLockingFailureException`) y `423 Locked`.
- [x] 3.2 Implementar `StoreContextResolver` en `common/context` para resolver la tienda en rutas públicas (`/api/v1/public/**`) mediante el header opcional `X-Store-Slug` con fallback a `app.default-store-slug=las-mili-y-una`, y en rutas administrativas (`/api/v1/admin/**`) exclusivamente desde el claim `store_id` del JWT autenticado.
- [x] 3.3 Implementar `SeederProperties` y `DataSeeder` (`ApplicationRunner` condicional con `app.seeder.enabled`) en `common/seed` que cree de forma idempotente la tienda `"Las Mili y Una"` (`slug: las-mili-y-una`) y el usuario Admin inicial vinculado a dicha tienda con `default_store_id`.

## 4. Seguridad Stateless, Login JWT y Configuración CORS / OpenAPI

- [x] 4.1 Implementar `JwtProperties`, `JwtService` (emisión de JWT HMAC-SHA256 con Nimbus `JwtEncoder` incluyendo claims `sub`, `email`, `role`, `store_id` y TTL configurable default 12h) y `SecurityConfig` (`SecurityFilterChain` stateless, `NimbusJwtDecoder`, mapeo de claim `role` a `ROLE_<ROLE>`, `BCryptPasswordEncoder` y entry points RFC 7807).
- [x] 4.2 Implementar `CorsConfig` parametrizado con `app.cors.allowed-origins` y `OpenApiConfig` con esquema de seguridad Bearer JWT.
- [x] 4.3 Implementar `LoginRequest`, `LoginResponse`, `AuthService` y `AuthController` (`POST /api/v1/auth/login`) devolviendo JWT Bearer o `401 Unauthorized` con `ProblemDetail` `"Credenciales inválidas"`.

## 5. Endpoints de Modo Operativo y Guard `@RequireOnlineStoreOpen`

- [x] 5.1 Implementar `StoreStatusResponse`, `UpdateOperationalModeRequest`, `StoreService`, `PublicStoreController` (`GET /api/v1/public/store/status`) y `AdminStoreController` (`PATCH /api/v1/admin/store/operational-mode`).
- [x] 5.2 Implementar la anotación `@RequireOnlineStoreOpen`, el interceptor `StoreOperationalModeInterceptor` y su registro en `WebMvcConfig`.

## 6. Testing de Integración con Testcontainers (PostgreSQL 16)

- [x] 6.1 Crear la configuración base de tests de integración con Testcontainers (`postgres:16-alpine` con `@ServiceConnection`) y verificar que el contexto levanta, Flyway aplica `V1__init_core_schema.sql`, Hibernate valida todas las entidades (`ddl-auto=validate`) y `DataSeeder` es idempotente.
- [x] 6.2 Crear tests de integración de base de datos verificando los `CHECK` constraints defensivos (`stock_available >= 0`, `unit_price >= 0`, `amount <> 0`), unicidad multi-tenant (`(store_id, sku)`, `(store_id, order_number)`) y concurrencia optimista (`@Version` en `Product`).
- [x] 6.3 Crear tests de integración para `POST /api/v1/auth/login` (login exitoso con claims JWT completos y fallos con `401 ProblemDetail`), `GET /api/v1/public/store/status` (con default slug y con header `X-Store-Slug`), `PATCH /api/v1/admin/store/operational-mode` (con `ROLE_ADMIN`, sin token `401`, con `ROLE_MERCHANT` `403`) y el guard `@RequireOnlineStoreOpen` respondiendo `HTTP 423 Locked` con `ProblemDetail` en español cuando el modo es `POS_OPEN_WEB_PAUSED`.
