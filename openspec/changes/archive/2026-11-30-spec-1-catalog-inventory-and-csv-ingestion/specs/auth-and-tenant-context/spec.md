# auth-and-tenant-context Spec Delta

## ADDED Requirements

### Requirement: Authenticated Session Context Endpoint (/api/v1/auth/me)
El sistema MUST exponer `GET /api/v1/auth/me` que valida el JWT Bearer, verifica en la tabla `users` que el usuario del claim `sub` exista y tenga `is_active = true`, resuelve la tienda del claim `store_id` y responde `HTTP 200 OK` con `{ userId, email, role, storeId, storeName, storeSlug, operationalMode }`. Si el token falta/es inválido o el usuario está inactivo, MUST responder `HTTP 401 Unauthorized` con `ProblemDetail` (RFC 7807) en español.

#### Scenario: Consulta exitosa de sesion actual con usuario activo
- **WHEN** un usuario autenticado y activo envía `GET /api/v1/auth/me` con un header `Authorization: Bearer <token>` válido
- **THEN** el sistema responde `HTTP 200 OK` con `userId`, `email`, `role`, `storeId`, `storeName`, `storeSlug` y el `operationalMode` actual de la tienda en base de datos

#### Scenario: Rechazo de sesion cuando el usuario fue desactivado despues de emitir el JWT
- **WHEN** se envía `GET /api/v1/auth/me` con un JWT criptográficamente válido cuyo usuario tiene `is_active = false` en la tabla `users`
- **THEN** el sistema responde `HTTP 401 Unauthorized` con `ProblemDetail` en español
