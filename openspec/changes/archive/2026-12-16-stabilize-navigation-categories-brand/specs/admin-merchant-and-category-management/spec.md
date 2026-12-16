# Spec Delta

## MODIFIED Requirements

### Requirement: Store-Scoped Admin Category CRUD with Unique Slug
El sistema MUST proveer endpoints bajo `/api/v1/admin/categories` (`ROLE_ADMIN`) para crear, listar, editar y desactivar categorías en la tienda del administrador. El sistema MUST generar o normalizar el `slug` en minúsculas sin tildes separado por guiones (`-`) y rechazar duplicados dentro del mismo `store_id` con `HTTP 409 Conflict` y `ProblemDetail` en español. Al renombrar una categoría, los productos asociados mediante `category_id` MUST reflejar inmediatamente el nuevo nombre (y slug) tanto en los listados administrativos como en los públicos, sin depender de copias en texto plano.

#### Scenario: Creacion de categoria con generacion automatica de slug sin tildes
- **WHEN** un administrador envía `POST /api/v1/admin/categories` con `{ "name": "Velas & Aromas Cerámica" }`
- **THEN** el sistema genera `slug = "velas-aromas-ceramica"` para la tienda del admin, persiste la categoría activa y responde `HTTP 201 Created`

#### Scenario: Rechazo por categoria con slug duplicado en la misma tienda
- **WHEN** un administrador intenta crear o renombrar una categoría cuyo `slug` normalizado colisiona con otra categoría de la misma tienda
- **THEN** el sistema responde `HTTP 409 Conflict` con `ProblemDetail` en español

#### Scenario: Renombre de categoria se propaga inmediatamente a productos en admin y tienda publica
- **WHEN** un administrador renombra una categoría existente vía `PATCH /api/v1/admin/categories/{categoryId}` que ya tiene productos asociados por `category_id`
- **THEN** las consultas posteriores a `GET /api/v1/admin/products` y `GET /api/v1/public/catalog/products` devuelven el nuevo `categoryName` (y el nuevo `categorySlug` en catálogo público) para esos productos, y el filtrado por `categoryId` y por el nuevo `categorySlug` continúa encontrando los productos asociados
