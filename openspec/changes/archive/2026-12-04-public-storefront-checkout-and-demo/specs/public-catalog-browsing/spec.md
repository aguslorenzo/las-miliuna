# Spec Delta

## MODIFIED Requirements

### Requirement: Lightweight Public Categories and Merchants Endpoints
El sistema MUST exponer:
- `GET /api/v1/public/catalog/categories`: devuelve la lista de categorías activas (`is_active = true`) de la tienda ordenadas alfabéticamente por `name` (`id`, `name`, `slug`).
- `GET /api/v1/public/catalog/merchants`: devuelve la lista de emprendedores activos en la tienda (`store_merchants.is_active = true`) ordenados alfabéticamente por `brandName`, incluyendo `merchantId`, `brandName`, `skuPrefix`, `publicBio`, `coverImageUrl`, `location` e `instagramHandle` (admitiendo `null` cuando no estén cargados, y sin exponer notas internas ni datos de contacto privados).

#### Scenario: Listado publico de categorias y emprendedores activos para filtros del frontend
- **WHEN** el frontend consulta `GET /api/v1/public/catalog/categories` y `GET /api/v1/public/catalog/merchants`
- **THEN** el sistema responde `HTTP 200 OK` en ambos endpoints devolviendo únicamente las categorías y los emprendedores con `is_active = true` en la tienda resuelta

#### Scenario: Exposicion de campos de perfil publico de emprendedores sin filtrar datos privados
- **WHEN** un emprendedor activo tiene cargados `public_bio`, `cover_image_url`, `location`, `instagram_handle` y `notes` internas, y un cliente consulta `GET /api/v1/public/catalog/merchants`
- **THEN** el sistema devuelve `publicBio`, `coverImageUrl`, `location` e `instagramHandle` con sus valores correspondientes y omite `notes`, `contactPhone` y `contactEmail` de la respuesta pública
