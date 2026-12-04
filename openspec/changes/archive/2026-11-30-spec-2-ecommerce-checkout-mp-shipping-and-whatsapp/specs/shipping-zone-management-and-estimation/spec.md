# shipping-zone-management-and-estimation Specification

## Purpose

Define la administración de zonas de envío por tienda configurables mediante patrones de códigos postales (`exact`, `range`, `prefix`, `wildcard`) con prioridad y el endpoint público de estimación informativa de costo de envío por código postal para el carrito de compras.

## ADDED Requirements

### Requirement: Admin Shipping Zone CRUD Endpoints
El sistema MUST exponer bajo `/api/v1/admin/shipping-zones` (restringido a `ROLE_ADMIN`) los endpoints `POST`, `GET`, `PATCH /{id}` y `DELETE /{id}` para crear, listar, actualizar y desactivar zonas de envío de la tienda del administrador (`name`, `zipCodePatterns`, `price >= 0`, `priority`, `isActive`).

#### Scenario: Creacion y listado de zonas de envio por el administrador
- **WHEN** un usuario con `ROLE_ADMIN` envía `POST /api/v1/admin/shipping-zones` con `{ "name": "Córdoba Capital", "zipCodePatterns": "5000-5099, 5105", "price": 4500.00, "priority": 100 }`
- **THEN** el sistema persiste la zona en la tienda del admin y responde `HTTP 201 Created` con la zona creada y `isActive: true`

#### Scenario: Rechazo de zona de envio con patron de codigo postal vacio o precio negativo
- **WHEN** un usuario con `ROLE_ADMIN` envía `POST /api/v1/admin/shipping-zones` con `zipCodePatterns` vacío o `price` menor a `0`
- **THEN** el sistema responde `HTTP 400 Bad Request` con `ProblemDetail` RFC 7807 en español detallando el error de validación

### Requirement: Public Zip Code Shipping Cost Estimator
El sistema MUST exponer el endpoint público `GET /api/v1/public/shipping/estimate?zipCode={zipCode}` que normaliza los dígitos del código postal y evalúa las zonas activas de la tienda ordenadas por especificidad de coincidencia (`EXACT` > `RANGE` > `PREFIX` > `WILDCARD`) y `priority DESC`.

#### Scenario: Coincidencia de codigo postal por especificidad y prioridad
- **WHEN** existen en la tienda una zona `"Resto del País"` (`zipCodePatterns = "*"`, `priority = 1`, `price = 8500.00`) y una zona `"Córdoba Capital"` (`zipCodePatterns = "5000-5099"`, `priority = 50`, `price = 4500.00`) y un cliente consulta `GET /api/v1/public/shipping/estimate?zipCode=5000`
- **THEN** el sistema responde `HTTP 200 OK` con `{ "matched": true, "zoneName": "Córdoba Capital", "estimatedPrice": 4500.00 }` y una etiqueta informativa en español

#### Scenario: Fallback informativo cuando el codigo postal no coincide con ninguna zona activa
- **WHEN** un cliente consulta `GET /api/v1/public/shipping/estimate?zipCode=9410` y ninguna zona activa de la tienda cubre ese código postal
- **THEN** el sistema responde `HTTP 200 OK` con `{ "matched": false, "zoneId": null, "zoneName": null, "estimatedPrice": null, "label": "Envío a coordinar con la tienda" }`
