# Spec Delta

## MODIFIED Requirements

### Requirement: Category Management Modal within Admin Catalog
La pantalla `/admin/catalogo` MUST incluir un acceso rápido "Gestionar Categorías" que abra un modal o drawer conectado a `/api/v1/admin/categories` para listar categorías, crear nuevas (`POST`), editar nombre/slug/estado (`PATCH /{id}`) y desactivar lógicamente (`DELETE /{id}`), refrescando inmediatamente tanto el selector de categorías como el nombre de categoría mostrado en la grilla de productos sin abandonar la página, sin perder ediciones inline pendientes y manteniendo activo el filtro por categoría (`categoryId`) aun cuando se regenere el `slug`.

#### Scenario: Creacion y desactivacion de categoria desde el modal
- **WHEN** el administrador crea una categoría nueva y desactiva otra desde "Gestionar Categorías"
- **THEN** los cambios se persisten vía `/api/v1/admin/categories` y el filtro de categorías del catálogo se actualiza inmediatamente

#### Scenario: Renombre de categoria refresca la grilla y preserva filtro y cambios inline pendientes
- **WHEN** el administrador renombra una categoría desde "Gestionar Categorías" mientras la grilla de `/admin/catalogo` muestra productos de esa categoría (incluso con el filtro por categoría activo o con ediciones inline sin guardar)
- **THEN** la columna de categoría de la grilla y el selector de filtros reflejan inmediatamente el nuevo nombre, el filtro activo por `categoryId` continúa seleccionando la categoría renombrada aunque cambie su `slug`, y si no hay filas modificadas sin guardar se refresca también el listado contra el backend
