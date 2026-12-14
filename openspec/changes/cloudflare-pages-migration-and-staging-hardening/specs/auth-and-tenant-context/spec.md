# Spec Delta

## MODIFIED Requirements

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
