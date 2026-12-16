# public-storefront-web Specification

## Purpose

Define el comportamiento observable de la tienda pública web (`/frontend`): cliente HTTP con manejo uniforme de errores RFC 7807, visibilidad del modo operativo del local, navegación conectada en Inicio, Catálogo con filtros y paginación sincronizados con la URL, y sección de Emprendedores.

## Requirements

### Requirement: Centralized Public API Client with RFC 7807 Error Parsing
La aplicación web MUST consumir la API del backend usando `VITE_API_BASE_URL` (con fallback `http://localhost:8080`), soportar solicitudes JSON, envíos `FormData` multipart (sin sobrescribir `Content-Type`) y descargas binarias (`Blob`) autenticadas, y parsear las respuestas de error `application/problem+json` (RFC 7807) exponiendo un error tipado con `status`, `title`, `detail`, `errorCode`, `errors` y `rowErrors` para mostrar mensajes claros en español al usuario.

#### Scenario: Parseo de error ProblemDetail ante fallo de negocio del backend
- **WHEN** el backend responde con un estado HTTP `4xx` o `5xx` y cuerpo RFC 7807 (`title`, `detail`, `status`, `errorCode`)
- **THEN** el cliente API rechaza la promesa con un error estructurado que preserva `status`, `errorCode`, `errors`, `rowErrors` y el mensaje legible `detail` (o `title` como respaldo)

#### Scenario: Envio multipart FormData y descarga de Blob autenticado
- **WHEN** un módulo administrativo sube un archivo mediante `FormData` o solicita la descarga de un archivo CSV autenticado
- **THEN** el cliente envía la cabecera `Authorization: Bearer` correspondiente sin forzar `Content-Type: application/json` en `FormData` y devuelve el `Blob` en descargas binarias

### Requirement: Store Operational Mode Banner and Purchase Guard
Al iniciar la aplicación, el frontend MUST consultar `GET /api/v1/public/store/status`. Cuando `operationalMode` sea `POS_OPEN_WEB_PAUSED`, la tienda MUST mostrar un banner `sticky` visible durante el scroll (por debajo de drawers y modales) comunicando claramente el "modo vidriera" mientras el local físico está abierto, permitiendo navegar libremente el catálogo pero deshabilitando la confirmación de compra con una explicación clara.

#### Scenario: Local fisico abierto pausa compras online sin bloquear navegacion
- **WHEN** `GET /api/v1/public/store/status` devuelve `operationalMode = "POS_OPEN_WEB_PAUSED"`
- **THEN** se renderiza un aviso persistente y `sticky` de modo vidriera en la tienda, el catálogo sigue siendo navegable y el botón para confirmar la compra queda deshabilitado indicando el motivo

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
La pantalla de Emprendedores MUST obtener la lista de emprendedores activos desde `GET /api/v1/public/catalog/merchants`, manteniendo el efecto de tarjeta flip con `brandName`, `publicBio`, `coverImageUrl`, `location` e `instagramHandle` (mostrando respaldos visuales limpios cuando algún campo opcional sea `null`) y un enlace directo "Ver productos" en el dorso que navegue de forma confiable a `/catalogo?merchantIds={merchantId}` sin volver a girar la tarjeta.

#### Scenario: Tarjeta de emprendedor con campos opcionales nulos renderiza sin errores
- **WHEN** `GET /api/v1/public/catalog/merchants` devuelve un emprendedor con `coverImageUrl = null` y `publicBio = null`
- **THEN** la tarjeta renderiza con un fondo/placeholder visual limpio, un texto de presentación por defecto y un botón "Ver productos" que navega a `/catalogo?merchantIds={merchantId}`

#### Scenario: Clic en Ver productos desde el dorso navega sin revertir el giro
- **WHEN** el visitante gira una tarjeta de emprendedor y hace clic en "Ver productos" en el dorso
- **THEN** la cara frontal inactiva no intercepta el evento y el navegador navega directamente a `/catalogo?merchantIds={merchantId}` sin girar nuevamente la tarjeta

### Requirement: Automatic Scroll Reset and Connected Footer Navigation
Al cambiar de ruta principal, al cambiar la categoría (`categorySlug`) o el término de búsqueda (`q`) en `/catalogo`, o al hacer clic explícitamente sobre la ruta actual, la aplicación web MUST desplazar la ventana al inicio superior (`scrollTo(0, 0)`), sin disparar saltos al alternar filtros secundarios (`onlyInStock`, `merchantIds`, `sort`). Los enlaces de navegación del pie de página MUST apuntar a las rutas SPA reales (`/`, `/catalogo`, `/emprendedores`, `/nosotras`).

#### Scenario: Cambio de ruta desde el pie de pagina reinicia el scroll arriba
- **WHEN** un visitante scrollea hasta el pie de página de `/` y hace clic en "Catálogo", "Emprendedores" o "Nosotras"
- **THEN** la aplicación navega a la ruta SPA correspondiente (`/catalogo`, `/emprendedores` o `/nosotras`) y posiciona el scroll en `(0, 0)`

#### Scenario: Clic explicito en la ruta actual reinicia el scroll arriba
- **WHEN** un visitante se encuentra al final de `/` y hace clic en "Inicio" en el pie de página o en el logo del encabezado
- **THEN** la aplicación detecta la navegación explícita sobre la misma ruta y posiciona el scroll en `(0, 0)`

#### Scenario: Cambio de categoria o busqueda en catalogo reinicia el scroll sin afectar filtros secundarios
- **WHEN** un visitante cambia `categorySlug` desde Inicio o envía una nueva búsqueda `q` en `/catalogo`
- **THEN** la ventana se desplaza a `(0, 0)`, mientras que alternar `onlyInStock`, `merchantIds` o `sort` desde el desplegable de filtros preserva la posición actual de scroll

### Requirement: Unified Public Storefront Brand Identity and Document Language
El documento HTML raíz de la aplicación web MUST declarar el idioma `es-AR` y toda referencia visible de marca en la tienda pública, metadatos y textos de interfaz MUST utilizar de forma uniforme el nombre `"Las Miliuna"` sin variantes antiguas.

#### Scenario: Documento raiz y vistas publicas muestran identidad unificada
- **WHEN** un visitante carga la tienda pública web
- **THEN** el elemento raíz HTML declara `lang="es-AR"`, el título y metadatos visibles no contienen variantes antiguas de la marca y todos los textos públicos utilizan `"Las Miliuna"`
