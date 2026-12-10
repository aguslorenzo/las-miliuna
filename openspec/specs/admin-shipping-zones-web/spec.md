# admin-shipping-zones-web Specification

## Purpose

Define la interfaz administrativa `/admin/envios` para probar la estimación pública de envío por código postal y administrar las zonas de envío de la tienda (alta, edición, prioridad, patrones de código postal y desactivación/reactivación), cerrando definitivamente el reemplazo de placeholders del Panel Admin.

## Requirements

### Requirement: Live Zip Code Shipping Estimator Tester
La pantalla `/admin/envios` MUST incluir en su cabecera un probador rápido **"Probar código postal"** conectado a `GET /api/v1/public/shipping/estimate?zipCode=...` que permita ingresar un código postal y visualizar al instante si matcheó una zona activa, el nombre de la zona ganadora, el precio estimado en ARS o el mensaje de envío a coordinar.

#### Scenario: Prueba de codigo postal que matchea una zona activa
- **WHEN** el administrador escribe `"7000"` en el probador de código postal y presiona probar
- **THEN** la pantalla consulta `GET /api/v1/public/shipping/estimate?zipCode=7000` y muestra el nombre de la zona matcheada y su precio estimado en ARS

### Requirement: Shipping Zones CRUD with Pattern Syntax Guide and Soft Deactivation
La pantalla `/admin/envios` MUST listar zonas desde `GET /api/v1/admin/shipping-zones` y permitir crear/editar vía modal (`POST` / `PATCH`) con guía de sintaxis (`7000`, `7000-7099`, `70*`, `*` y prioridad), desactivar (`DELETE`) con `<ConfirmDialog />` y mostrar zonas desactivadas atenuadas con botón **"Reactivar"** (`PATCH { isActive: true }`).

#### Scenario: Creacion, desactivacion y reactivacion de una zona de envio
- **WHEN** el administrador crea una zona `"Tandil Centro"` con patrones `"7000"`, precio `3500` y prioridad `10`, luego la desactiva confirmando en `<ConfirmDialog />` y finalmente presiona "Reactivar"
- **THEN** la aplicación ejecuta `POST`, `DELETE` y `PATCH { isActive: true }` respectivamente, reflejando en cada paso el estado actualizado en la tabla sin recargar la página

### Requirement: Complete Admin Panel Routing without Placeholders
El enrutador administrativo MUST montar las páginas reales en `/admin/pos`, `/admin/ordenes`, `/admin/cuenta-corriente` y `/admin/envios`, eliminando completamente el componente `AdminPlaceholder.jsx`.

#### Scenario: Navegacion por todas las secciones del sidebar administrativo
- **WHEN** el administrador recorre cada enlace del menú lateral (`/admin`, `/admin/pos`, `/admin/ordenes`, `/admin/catalogo`, `/admin/emprendedores`, `/admin/cuenta-corriente`, `/admin/envios`)
- **THEN** cada ruta renderiza su módulo operativo real sin ningún placeholder pendiente
