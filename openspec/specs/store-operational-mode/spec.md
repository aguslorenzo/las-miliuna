# store-operational-mode Specification

## Purpose
Define el control del modo operativo de cada tienda (`ONLINE_OPEN` vs `POS_OPEN_WEB_PAUSED`), los endpoints público y administrativo para consultar y alternar dicho estado, el guard declarativo `@RequireOnlineStoreOpen` que bloquea operaciones web con `HTTP 423 Locked` durante la atención en local físico y el formato estándar de errores `ProblemDetail` (RFC 7807) en español.

## Requirements

### Requirement: Public Store Operational Status Endpoint
El sistema MUST exponer el endpoint público `GET /api/v1/public/store/status` que resuelve la tienda actual mediante `StoreContextResolver` y devuelve su estado operativo sin requerir autenticación.
- La respuesta (`HTTP 200 OK`) SHALL incluir: `storeId` (`UUID`), `name` (`String`), `slug` (`String`), `operationalMode` (`ONLINE_OPEN` o `POS_OPEN_WEB_PAUSED`), `onlineStoreOpen` (`boolean`, `true` cuando `operationalMode == ONLINE_OPEN`) y un mensaje descriptivo en español para el cliente.

#### Scenario: Consulta publica del estado operativo cuando la tienda online esta abierta
- **WHEN** un cliente realiza `GET /api/v1/public/store/status` y la tienda `"las-mili-y-una"` se encuentra en modo `ONLINE_OPEN`
- **THEN** el servidor responde `HTTP 200 OK` con `operationalMode: "ONLINE_OPEN"` y `onlineStoreOpen: true`

### Requirement: Admin Operational Mode Toggle Endpoint
El sistema MUST exponer el endpoint protegido `PATCH /api/v1/admin/store/operational-mode` (restringido a `ROLE_ADMIN`) que recibe `{ "operationalMode": "ONLINE_OPEN" | "POS_OPEN_WEB_PAUSED" }`, valida el payload con Bean Validation (`@NotNull`), resuelve el `store_id` desde el claim `store_id` del JWT autenticado y actualiza `stores.operational_mode` y `stores.updated_at`.

#### Scenario: Cambio de modo operativo a POS_OPEN_WEB_PAUSED por el administrador
- **WHEN** un usuario con `ROLE_ADMIN` envía `PATCH /api/v1/admin/store/operational-mode` con `{ "operationalMode": "POS_OPEN_WEB_PAUSED" }` y un JWT válido
- **THEN** el sistema actualiza la tienda del administrador a `POS_OPEN_WEB_PAUSED` en la base de datos y responde `HTTP 200 OK` con el nuevo estado operativo reflejado inmediatamente en subsecuentes consultas a `GET /api/v1/public/store/status`

### Requirement: Declarative Guard `@RequireOnlineStoreOpen` with HTTP 423 Locked
El sistema MUST proveer una anotación `@RequireOnlineStoreOpen` aplicable a métodos o clases de controladores (`@Target({ElementType.METHOD, ElementType.TYPE})`) y un `StoreOperationalModeInterceptor` (`HandlerInterceptor`) registrado en Spring WebMVC.
- Cuando una petición HTTP apunta a un handler anotado con `@RequireOnlineStoreOpen`, el interceptor SHALL resolver la tienda activa mediante `StoreContextResolver` y verificar su `operationalMode`.
- Si `operationalMode == POS_OPEN_WEB_PAUSED`, el interceptor MUST abortar la ejecución antes de invocar al controlador lanzando `StoreWebPausedException`.
- Si `operationalMode == ONLINE_OPEN`, el interceptor MUST permitir que la petición continúe normalmente hacia el controlador.

#### Scenario: Bloqueo con HTTP 423 Locked en endpoint anotado con @RequireOnlineStoreOpen cuando la web esta pausada
- **WHEN** la tienda se encuentra en modo `POS_OPEN_WEB_PAUSED` y un cliente invoca un endpoint anotado con `@RequireOnlineStoreOpen`
- **THEN** `StoreOperationalModeInterceptor` intercepta la petición y el sistema responde `HTTP 423 Locked` con `ProblemDetail` (RFC 7807) en español indicando que la tienda online está pausada temporalmente porque el local físico se encuentra atendiendo al público

#### Scenario: Paso permitido en endpoint anotado con @RequireOnlineStoreOpen cuando la tienda esta ONLINE_OPEN
- **WHEN** la tienda se encuentra en modo `ONLINE_OPEN` y un cliente invoca un endpoint anotado con `@RequireOnlineStoreOpen`
- **THEN** `StoreOperationalModeInterceptor` permite la ejecución normal del controlador

### Requirement: Standardized Spanish RFC 7807 ProblemDetail Error Handling
El sistema MUST centralizar el manejo de excepciones en un `GlobalExceptionHandler` (`@RestControllerAdvice`) que devuelva respuestas en formato estándar `ProblemDetail` (RFC 7807, `application/problem+json`) con títulos y mensajes (`title`, `detail`) en español e incluyendo las propiedades adicionales `timestamp` (`Instant`) y `errorCode` (`String`):
- `StoreWebPausedException` -> `HTTP 423 Locked` (`errorCode: "STORE_WEB_PAUSED"`)
- `ResourceNotFoundException` -> `HTTP 404 Not Found` (`errorCode: "RESOURCE_NOT_FOUND"`)
- `BusinessConflictException` y `ObjectOptimisticLockingFailureException` -> `HTTP 409 Conflict` (`errorCode: "BUSINESS_CONFLICT"` / `"CONCURRENCY_CONFLICT"`)
- `BadCredentialsException` / errores de login -> `HTTP 401 Unauthorized` (`errorCode: "INVALID_CREDENTIALS"`, detalle `"Credenciales inválidas"`)
- `MethodArgumentNotValidException` -> `HTTP 400 Bad Request` (`errorCode: "VALIDATION_ERROR"`, con mapa/lista de errores de campos en español)

#### Scenario: Formato RFC 7807 en espanol ante respuesta 423 Locked
- **WHEN** se dispara `StoreWebPausedException`
- **THEN** el cuerpo de la respuesta tiene status `423`, `title: "Tienda online pausada temporalmente"`, `detail` en español, `errorCode: "STORE_WEB_PAUSED"` y `timestamp` en formato ISO-8601
