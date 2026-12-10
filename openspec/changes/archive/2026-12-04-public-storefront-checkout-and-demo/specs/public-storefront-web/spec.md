# Spec Delta

## Purpose

Define el comportamiento observable de la tienda pública web (`/frontend`): cliente HTTP con manejo uniforme de errores RFC 7807, visibilidad del modo operativo del local, navegación conectada en Inicio, Catálogo con filtros y paginación sincronizados con la URL, y sección de Emprendedores.

## ADDED Requirements

### Requirement: Centralized Public API Client with RFC 7807 Error Parsing
La aplicación web MUST consumir la API del backend usando `VITE_API_BASE_URL` (con fallback `http://localhost:8080`) y parsear las respuestas de error `application/problem+json` (RFC 7807) exponiendo un error tipado con `status`, `title`, `detail`, `errorCode` y `errors` (errores de campo) para mostrar mensajes claros en español al usuario.

#### Scenario: Parseo de error ProblemDetail ante fallo de negocio del backend
- **WHEN** el backend responde con un estado HTTP `4xx` o `5xx` y cuerpo RFC 7807 (`title`, `detail`, `status`, `errorCode`)
- **THEN** el cliente API rechaza la promesa con un error estructurado que preserva `status`, `errorCode` y el mensaje legible `detail` (o `title` como respaldo)

### Requirement: Store Operational Mode Banner and Purchase Guard
Al iniciar la aplicación, el frontend MUST consultar `GET /api/v1/public/store/status`. Cuando `operationalMode` sea `POS_OPEN_WEB_PAUSED`, la tienda MUST mostrar un banner visible pero no invasivo informando que el local físico está abierto y las compras online están pausadas temporalmente, permitiendo navegar libremente el catálogo pero deshabilitando la confirmación de compra con una explicación clara.

#### Scenario: Local fisico abierto pausa compras online sin bloquear navegacion
- **WHEN** `GET /api/v1/public/store/status` devuelve `operationalMode = "POS_OPEN_WEB_PAUSED"`
- **THEN** se renderiza un aviso persistente en la tienda, el catálogo sigue siendo navegable y el botón para confirmar la compra queda deshabilitado indicando el motivo

### Requirement: Connected Home Categories, Featured Products, and Global Search
La pantalla de Inicio MUST cargar las categorías activas desde `GET /api/v1/public/catalog/categories` navegando al hacer clic a `/catalogo?categorySlug={slug}`, cargar los productos destacados desde `GET /api/v1/public/catalog/products` con botón funcional de agregar al carrito, y la barra de búsqueda global MUST navegar a `/catalogo?q={texto}` al enviarse.

#### Scenario: Seleccion de categoria en Inicio navega al catalogo filtrado
- **WHEN** un visitante hace clic en una categoría en "Explorá por Categoría" en la pantalla de Inicio
- **THEN** el navegador navega a `/catalogo?categorySlug={slug}` y el catálogo muestra únicamente productos de esa categoría

#### Scenario: Busqueda desde la barra de navegacion filtra el catalogo
- **WHEN** un visitante escribe un término en la barra de búsqueda del encabezado y envía la búsqueda
- **THEN** el navegador navega a `/catalogo?q={termino}` y el catálogo consulta al backend con `q={termino}`

### Requirement: URL-Synchronized Public Catalog with Real Filters, Pagination, and Fallbacks
La pantalla de Catálogo MUST consultar `GET /api/v1/public/catalog/products` sincronizando con query params (`categorySlug`, `merchantIds`, `q`, `onlyInStock`, `sort`, `page`), con filtros de categoría, multi-selección de emprendedores, solo en stock y paginación. Cada tarjeta MUST mostrar precios en ARS, badge "Sin stock" con botón deshabilitado cuando `inStock === false`, y placeholder cuando `imageUrl` sea `null`.

#### Scenario: Producto sin stock muestra badge y bloquea agregado al carrito
- **WHEN** el catálogo renderiza un producto con `inStock = false`
- **THEN** la tarjeta muestra un badge "Sin stock" y el botón "Agregar al Carrito" está deshabilitado

#### Scenario: Producto sin imagen aprobada muestra placeholder visual
- **WHEN** el catálogo renderiza un producto con `imageUrl = null`
- **THEN** la tarjeta renderiza un placeholder visual limpio en lugar de una imagen rota

#### Scenario: Filtros y paginacion se preservan en la URL
- **WHEN** un visitante selecciona una categoría, uno o más emprendedores, activa "Solo con stock" y cambia de página
- **THEN** los parámetros se reflejan en la URL y recargar la página restaura exactamente la misma consulta contra el backend

### Requirement: Connected Entrepreneurs Showcase with Graceful Fallbacks
La pantalla de Emprendedores MUST obtener la lista de emprendedores activos desde `GET /api/v1/public/catalog/merchants`, manteniendo el efecto de tarjeta flip con `brandName`, `publicBio`, `coverImageUrl`, `location` e `instagramHandle` (mostrando respaldos visuales limpios cuando algún campo opcional sea `null`) y un enlace directo a `/catalogo?merchantIds={merchantId}`.

#### Scenario: Tarjeta de emprendedor con campos opcionales nulos renderiza sin errores
- **WHEN** `GET /api/v1/public/catalog/merchants` devuelve un emprendedor con `coverImageUrl = null` y `publicBio = null`
- **THEN** la tarjeta renderiza con un fondo/placeholder visual limpio, un texto de presentación por defecto y un botón "Ver productos" que navega a `/catalogo?merchantIds={merchantId}`
