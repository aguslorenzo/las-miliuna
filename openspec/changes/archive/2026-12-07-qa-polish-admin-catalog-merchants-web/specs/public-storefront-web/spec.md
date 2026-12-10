# Spec Delta

## MODIFIED Requirements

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

### Requirement: Connected Entrepreneurs Showcase with Graceful Fallbacks
La pantalla de Emprendedores MUST obtener la lista de emprendedores activos desde `GET /api/v1/public/catalog/merchants`, manteniendo el efecto de tarjeta flip con `brandName`, `publicBio`, `coverImageUrl`, `location` e `instagramHandle` (mostrando respaldos visuales limpios cuando algún campo opcional sea `null`) y un enlace directo "Ver productos" en el dorso que navegue de forma confiable a `/catalogo?merchantIds={merchantId}` sin volver a girar la tarjeta.

#### Scenario: Tarjeta de emprendedor con campos opcionales nulos renderiza sin errores
- **WHEN** `GET /api/v1/public/catalog/merchants` devuelve un emprendedor con `coverImageUrl = null` y `publicBio = null`
- **THEN** la tarjeta renderiza con un fondo/placeholder visual limpio, un texto de presentación por defecto y un botón "Ver productos" que navega a `/catalogo?merchantIds={merchantId}`

#### Scenario: Clic en Ver productos desde el dorso navega sin revertir el giro
- **WHEN** el visitante gira una tarjeta de emprendedor y hace clic en "Ver productos" en el dorso
- **THEN** la cara frontal inactiva no intercepta el evento y el navegador navega directamente a `/catalogo?merchantIds={merchantId}` sin girar nuevamente la tarjeta
