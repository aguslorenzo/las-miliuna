# auth-and-tenant-context Specification

## Purpose
Define el contrato de autenticación stateless mediante JWT Bearer (HMAC-SHA256 con OAuth2 Resource Server), autorización por roles (`ROLE_ADMIN`, `ROLE_MERCHANT`), login con TTL extendido para operación continua de caja POS y resolución transparente de `store_id` sin exponer identificadores de tienda en las URLs.

## Requirements

### Requirement: Stateless JWT Authentication via OAuth2 Resource Server
El sistema MUST implementar seguridad HTTP stateless utilizando Spring Security y `spring-boot-starter-oauth2-resource-server` con firma simétrica `HMAC-SHA256` (`NimbusJwtEncoder` y `NimbusJwtDecoder`).
- Las rutas `/api/v1/public/**`, `/api/v1/auth/login`, `/actuator/health`, `/v3/api-docs/**` y `/swagger-ui/**` SHALL ser públicas (`permitAll()`).
- Las rutas `/api/v1/admin/**` SHALL requerir un token JWT válido con rol `ADMIN` (`ROLE_ADMIN`).
- La configuración CORS MUST parametrizar los orígenes permitidos mediante la propiedad `app.cors.allowed-origins` (`CORS_ALLOWED_ORIGINS`, manteniendo `http://localhost:5173,http://localhost:3000` por defecto en local) y soportar tanto orígenes exactos como patrones de origen (por ejemplo `https://*.pages.dev`) junto con `allowCredentials(true)`.

#### Scenario: Acceso denegado a ruta administrativa sin token JWT
- **WHEN** un cliente envía una petición a cualquier endpoint bajo `/api/v1/admin/**` sin header `Authorization: Bearer <token>`
- **THEN** el servidor responde con `HTTP 401 Unauthorized`

#### Scenario: Acceso denegado a ruta administrativa con rol insuficiente
- **WHEN** un cliente envía una petición a `/api/v1/admin/**` con un JWT válido cuyo claim `role` es `MERCHANT`
- **THEN** el servidor responde con `HTTP 403 Forbidden`

#### Scenario: Preflight CORS permitido para subdominio de Cloudflare Pages con patron wildcard
- **WHEN** `app.cors.allowed-origins` incluye `https://*.pages.dev` y un navegador envía una solicitud `OPTIONS` preflight con `Origin: https://preview-123.las-miliuna.pages.dev`
- **THEN** el servidor responde con `Access-Control-Allow-Origin: https://preview-123.las-miliuna.pages.dev` y `Access-Control-Allow-Credentials: true`

#### Scenario: Preflight CORS rechazado para origen no autorizado
- **WHEN** `app.cors.allowed-origins` solo autoriza `http://localhost:5173` y `https://*.pages.dev`, y llega una solicitud con `Origin: https://evil-domain.com`
- **THEN** el servidor rechaza la solicitud CORS sin emitir `Access-Control-Allow-Origin` para dicho origen

### Requirement: Admin Login Endpoint with Extended POS TTL
El sistema MUST exponer el endpoint público `POST /api/v1/auth/login` que recibe `{ "email": "...", "password": "..." }`, valida las credenciales contra la tabla `users` usando `BCryptPasswordEncoder` (verificando además `is_active = true`) y emite un JWT firmado con HMAC-SHA256.
- El JWT emitido MUST incluir los claims:
  - `sub`: UUID del usuario (`user.id`)
  - `email`: email del usuario
  - `role`: rol del usuario (`ADMIN` o `MERCHANT`)
  - `store_id`: UUID de la tienda asociada (`user.defaultStoreId`, o el UUID de la tienda resuelta por `app.default-store-slug` si `defaultStoreId` fuera nulo)
  - `iat` y `exp`: timestamps de emisión y expiración
- El tiempo de vida (TTL) del token MUST ser configurable mediante `app.security.jwt.expiration` con un valor por defecto de **12 horas** (`PT12H` / `43200` segundos) para soportar turnos completos de caja POS sin desconexiones.
- Ante email inexistente, contraseña incorrecta o usuario inactivo, el endpoint MUST responder con `HTTP 401 Unauthorized` y un cuerpo `ProblemDetail` (RFC 7807) en español con detalle genérico `"Credenciales inválidas"` sin revelar qué campo falló.

#### Scenario: Login exitoso de usuario Admin
- **WHEN** se envía `POST /api/v1/auth/login` con el email y password válidos del usuario Admin activo creado por el seeder
- **THEN** el sistema responde `HTTP 200 OK` con el token JWT Bearer, tiempo de expiración e información básica del usuario, y el JWT contiene los claims `sub`, `email`, `role="ADMIN"` y `store_id` válido

#### Scenario: Login fallido por contrasena incorrecta o usuario inexistente
- **WHEN** se envía `POST /api/v1/auth/login` con una contraseña inválida o un email no registrado
- **THEN** el sistema responde `HTTP 401 Unauthorized` con `Content-Type: application/problem+json` y mensaje `"Credenciales inválidas"`

### Requirement: Transparent Tenant Resolution without Store Identifiers in URLs
El sistema MUST resolver la tienda activa (`Store` / `store_id`) mediante un componente `StoreContextResolver` sin exponer `store_id` ni `slug` en los paths de las URLs:
1. **Rutas públicas (`/api/v1/public/**`)**: `StoreContextResolver` SHALL leer el header HTTP opcional `X-Store-Slug`; si el header no está presente o está vacío, SHALL utilizar el valor de la propiedad `app.default-store-slug` (`las-mili-y-una`). Luego resuelve la entidad `Store` por `slug` (o lanza `ResourceNotFoundException` traducida a `HTTP 404 Not Found` si el slug no existe).
2. **Rutas administrativas (`/api/v1/admin/**`)**: `StoreContextResolver` SHALL extraer el `store_id` (`UUID`) exclusivamente desde el claim `store_id` del `Jwt` presente en el `SecurityContext`, ignorando cualquier header `X-Store-Slug`.

#### Scenario: Resolucion de tienda publica por defecto sin header X-Store-Slug
- **WHEN** un cliente invoca un endpoint bajo `/api/v1/public/**` sin enviar el header `X-Store-Slug`
- **THEN** `StoreContextResolver` resuelve automáticamente la tienda cuyo `slug` coincide con `app.default-store-slug` (`las-mili-y-una`)

#### Scenario: Resolucion de tienda publica mediante header X-Store-Slug
- **WHEN** un cliente invoca un endpoint bajo `/api/v1/public/**` enviando `X-Store-Slug: otra-tienda-inexistente`
- **THEN** `StoreContextResolver` busca la tienda con slug `otra-tienda-inexistente` y, al no existir, el sistema responde `HTTP 404 Not Found` con `ProblemDetail` en español

#### Scenario: Resolucion de tienda administrativa exclusivamente desde el claim del JWT
- **WHEN** un administrador autenticado invoca un endpoint bajo `/api/v1/admin/**` enviando además un header `X-Store-Slug` arbitrario
- **THEN** `StoreContextResolver` ignora el header y utiliza exclusivamente el `store_id` firmado dentro del JWT

### Requirement: Authenticated Session Context Endpoint (/api/v1/auth/me)
El sistema MUST exponer `GET /api/v1/auth/me` que valida el JWT Bearer, verifica en la tabla `users` que el usuario del claim `sub` exista y tenga `is_active = true`, resuelve la tienda del claim `store_id` y responde `HTTP 200 OK` con `{ userId, email, role, storeId, storeName, storeSlug, operationalMode }`. Si el token falta/es inválido o el usuario está inactivo, MUST responder `HTTP 401 Unauthorized` con `ProblemDetail` (RFC 7807) en español.

#### Scenario: Consulta exitosa de sesion actual con usuario activo
- **WHEN** un usuario autenticado y activo envía `GET /api/v1/auth/me` con un header `Authorization: Bearer <token>` válido
- **THEN** el sistema responde `HTTP 200 OK` con `userId`, `email`, `role`, `storeId`, `storeName`, `storeSlug` y el `operationalMode` actual de la tienda en base de datos

#### Scenario: Rechazo de sesion cuando el usuario fue desactivado despues de emitir el JWT
- **WHEN** se envía `GET /api/v1/auth/me` con un JWT criptográficamente válido cuyo usuario tiene `is_active = false` en la tabla `users`
- **THEN** el sistema responde `HTTP 401 Unauthorized` con `ProblemDetail` en español
