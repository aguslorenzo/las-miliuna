# admin-merchants-web Specification

## Purpose

Define la interfaz administrativa `/admin/emprendedores` para listar, filtrar, dar de alta y editar emprendedores de la tienda, gestionando tanto sus condiciones comerciales internas como los campos del perfil público exhibidos en la tienda web.

## Requirements

### Requirement: Filterable Admin Merchants Listing
La pantalla `/admin/emprendedores` MUST consultar `GET /api/v1/admin/merchants` y mostrar un listado filtrable por texto (nombre de marca, prefijo SKU o contacto) y estado (`todos`, `activos`, `inactivos`), exhibiendo `brandName`, `skuPrefix`, `commissionPercentage` (%), `monthlySpaceFee` (ARS), `feeDueDay`, teléfono/email de contacto y badge de estado.

#### Scenario: Listado y filtrado por estado de emprendedores
- **WHEN** el administrador accede a `/admin/emprendedores` y filtra por emprendedores activos o busca por nombre de marca
- **THEN** la tabla muestra únicamente los emprendedores coincidentes con su prefijo SKU, comisión, alquiler mensual, día de vencimiento y datos de contacto

### Requirement: Merchant Create and Edit Modal with Commercial and Public Profile Sections
La pantalla MUST proveer un modal para crear (`POST /api/v1/admin/merchants`) y editar (`PATCH /api/v1/admin/merchants/{merchantId}`) emprendedores separado en dos secciones claras: datos comerciales/internos (`brandName`, `skuPrefix`, `commissionPercentage`, `monthlySpaceFee`, `feeDueDay`, `contactPhone`, `contactEmail`, `notes` aclarando que son internas privadas, e `isActive`) y perfil público (`publicBio`, `coverImageUrl` con vista previa cuando haya URL, `location`, `instagramHandle`).

#### Scenario: Alta de emprendedor con datos comerciales y perfil publico
- **WHEN** el administrador completa el formulario de nuevo emprendedor con `brandName`, `skuPrefix`, `commissionPercentage`, `monthlySpaceFee`, `feeDueDay` y campos de perfil público y confirma
- **THEN** se envía `POST /api/v1/admin/merchants` con los nombres de campo exactos del contrato, el modal se cierra y el nuevo emprendedor aparece en el listado

#### Scenario: Edicion de emprendedor muestra vista previa de imagen y maneja conflicto de prefijo SKU
- **WHEN** el administrador edita un emprendedor cargando una `coverImageUrl` válida o un `skuPrefix` ya utilizado por otro emprendedor
- **THEN** el formulario muestra una vista previa pequeña de la imagen de portada y, si el backend devuelve `HTTP 409 Conflict`, muestra el mensaje `detail` en español sin cerrar el modal
