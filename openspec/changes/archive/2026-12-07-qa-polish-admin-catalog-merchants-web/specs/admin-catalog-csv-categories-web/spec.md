# Spec Delta

## Purpose

Define la interfaz administrativa `/admin/catalogo` para gestionar el catálogo de productos en una grilla editable con guardado en lote y concurrencia optimista, filtros paginados por inventario e imágenes, alta/edición individual, administración de categorías y carga/descarga masiva de CSV por emprendedor.

## ADDED Requirements

### Requirement: Paginated Admin Catalog Grid with Multi-Criteria Filters
La pantalla `/admin/catalogo` MUST listar productos desde `GET /api/v1/admin/products` con paginación y filtros por texto (`q` insensible a tildes sobre SKU o nombre), emprendedor (`merchantId`), categoría (`categoryId`), semáforo de stock (`RED`, `YELLOW`, `GREEN`), estado de imagen (`NONE`, `PENDING_APPROVAL`, `APPROVED`) y estado activo/inactivo (`isActive`).

#### Scenario: Filtrado combinado de productos en el panel administrativo
- **WHEN** el administrador escribe `"ceramica"` en el buscador, selecciona un emprendedor, filtra por semáforo `YELLOW` y estado de imagen `PENDING_APPROVAL`
- **THEN** la pantalla consulta `GET /api/v1/admin/products` con esos parámetros y renderiza los resultados paginados con miniatura, badge de `imageStatus`, SKU, nombre, emprendedor, categoría, stock con semáforo, precio ARS y estado

### Requirement: Inline Editable Grid with Dirty-Row Batch Save and Concurrency Handling
La grilla MUST permitir editar inline stock disponible, precio unitario ARS, estado activo/inactivo y aprobación rápida de imagen (`PENDING_APPROVAL` a `APPROVED`), resaltando filas modificadas y habilitando "Guardar cambios" (con contador) y "Descartar cambios". Al guardar, MUST enviar a `PATCH /api/v1/admin/products/batch` únicamente `{ id, version }` junto con los campos realmente modificados por fila.

#### Scenario: Guardado en lote exitoso actualiza versiones y limpia filas modificadas
- **WHEN** el administrador modifica el precio y stock de dos filas y hace clic en "Guardar cambios"
- **THEN** la aplicación envía `PATCH /api/v1/admin/products/batch` con solo los campos cambiados y el `version` de cada fila, actualiza la grilla con las respuestas nuevas y limpia el estado de cambios pendientes

#### Scenario: Conflicto de concurrencia 409 ofrece recargar el catalogo
- **WHEN** `PATCH /api/v1/admin/products/batch` responde `HTTP 409 Conflict` (`CONCURRENCY_CONFLICT`)
- **THEN** la pantalla muestra una alerta clara en español explicando que otro proceso modificó un producto y ofrece un botón "Recargar catálogo" para refrescar versiones

#### Scenario: Cambio de filtro o pagina con cambios pendientes solicita confirmacion
- **WHEN** existen filas modificadas sin guardar y el administrador intenta cambiar de página o filtro
- **THEN** la interfaz solicita confirmación antes de descartar los cambios locales

### Requirement: Individual Product Creation, Full Edit Modal, and Quick Image Approval
La pantalla MUST ofrecer el botón "+ Agregar Producto" (`POST /api/v1/admin/products`) y una acción de edición completa por fila (`PATCH /api/v1/admin/products/{id}`) cubriendo emprendedor, categoría, SKU, nombre, descripción, precio unitario, stock disponible, umbral de bajo stock, visibilidad de canal, `imageUrl`, `imageStatus` y estado activo, además de un botón rápido "Aprobar" en filas con `imageStatus === 'PENDING_APPROVAL'`.

#### Scenario: Alta individual de producto actualiza el listado
- **WHEN** el administrador completa el modal "+ Agregar Producto" con datos válidos y confirma
- **THEN** se invoca `POST /api/v1/admin/products`, el modal se cierra y el catálogo refleja el nuevo producto con su SKU normalizado

#### Scenario: Aprobacion rapida de foto pendiente
- **WHEN** el administrador hace clic en "Aprobar" sobre una fila con `imageStatus = "PENDING_APPROVAL"`
- **THEN** la fila marca `imageStatus = "APPROVED"` (sin reenviar `imageUrl`) y tras guardar refleja el estado aprobado

### Requirement: Category Management Modal within Admin Catalog
La pantalla `/admin/catalogo` MUST incluir un acceso rápido "Gestionar Categorías" que abra un modal o drawer conectado a `/api/v1/admin/categories` para listar categorías, crear nuevas (`POST`), editar nombre/slug/estado (`PATCH /{id}`) y desactivar lógicamente (`DELETE /{id}`), refrescando el selector de categorías del catálogo sin abandonar la página.

#### Scenario: Creacion y desactivacion de categoria desde el modal
- **WHEN** el administrador crea una categoría nueva y desactiva otra desde "Gestionar Categorías"
- **THEN** los cambios se persisten vía `/api/v1/admin/categories` y el filtro de categorías del catálogo se actualiza inmediatamente

### Requirement: Merchant CSV Export with Direct or Selector Flow
La barra de acciones MUST incluir "Descargar Catálogo (CSV)" conectado a `GET /api/v1/admin/merchants/{merchantId}/catalog/csv`. Si hay un emprendedor filtrado, la descarga MUST bajar directamente `catalogo-{marca}.csv`; si el filtro está en "Todos", MUST abrir un mini-modal para elegir el emprendedor destino.

#### Scenario: Descarga CSV abre selector cuando no hay emprendedor filtrado
- **WHEN** el filtro de emprendedor está en "Todos" y el administrador hace clic en "Descargar Catálogo (CSV)"
- **THEN** se abre un mini-modal para seleccionar el emprendedor y al confirmar se descarga el archivo `catalogo-{marca}.csv`

### Requirement: Merchant CSV Import with Overwrite Mode and Row-Level Errors
La barra de acciones MUST incluir "Cargar Catálogo (CSV)" abriendo un modal conectado a `POST /api/v1/admin/merchants/{merchantId}/catalog/csv` con selector de emprendedor, archivo `.csv`, selector de `overwriteMode` (*Reposición* vs *Sobreescritura*), guía de columnas, resumen de `createdCount`/`updatedCount` y tabla detallada de `rowErrors` ante `HTTP 422`.

#### Scenario: Carga CSV con errores de validacion 422 lista errores fila por fila
- **WHEN** el administrador sube un archivo `.csv` con filas inválidas y el backend responde `HTTP 422` con `rowErrors`
- **THEN** el modal informa que no se aplicaron cambios y muestra una tabla en español con número de fila, columna, valor y motivo de cada error
