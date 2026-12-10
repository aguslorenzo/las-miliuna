# Spec Delta

## MODIFIED Requirements

### Requirement: Inline Editable Grid with Dirty-Row Batch Save and Concurrency Handling
La grilla MUST permitir editar inline stock disponible, precio unitario ARS, estado activo/inactivo y aprobación rápida de imagen (`PENDING_APPROVAL` a `APPROVED`), resaltando filas modificadas y habilitando "Guardar cambios" (con contador) y "Descartar cambios". Al guardar, MUST enviar a `PATCH /api/v1/admin/products/batch` únicamente `{ id, version }` junto con los campos realmente modificados por fila. Toda confirmación de descarte de cambios sin guardar MUST mostrarse con `<ConfirmDialog />` estilizado, sin usar `window.confirm`.

#### Scenario: Guardado en lote exitoso actualiza versiones y limpia filas modificadas
- **WHEN** el administrador modifica el precio y stock de dos filas y hace clic en "Guardar cambios"
- **THEN** la aplicación envía `PATCH /api/v1/admin/products/batch` con solo los campos cambiados y el `version` de cada fila, actualiza la grilla con las respuestas nuevas y limpia el estado de cambios pendientes

#### Scenario: Conflicto de concurrencia 409 ofrece recargar el catalogo
- **WHEN** `PATCH /api/v1/admin/products/batch` responde `HTTP 409 Conflict` (`CONCURRENCY_CONFLICT`)
- **THEN** la pantalla muestra una alerta clara en español explicando que otro proceso modificó un producto y ofrece un botón "Recargar catálogo" para refrescar versiones

#### Scenario: Cambio de filtro o pagina con cambios pendientes solicita confirmacion
- **WHEN** existen filas modificadas sin guardar y el administrador intenta cambiar de página, filtro o búsqueda
- **THEN** la interfaz abre `<ConfirmDialog />` (sin usar `window.confirm`) solicitando confirmación antes de descartar los cambios locales; si cancela, se preserva el filtro/búsqueda y las ediciones pendientes

### Requirement: Merchant CSV Import with Overwrite Mode and Row-Level Errors
La barra de acciones MUST incluir "Cargar Catálogo (CSV)" abriendo un modal conectado a `POST /api/v1/admin/merchants/{merchantId}/catalog/csv` con selector de emprendedor, archivo `.csv`, `overwriteMode` (*Reposición* vs *Sobreescritura*), guía de columnas y tabla de `rowErrors` ante `HTTP 422`. Tras un `200 OK`, MUST limpiar el archivo seleccionado y mostrar una vista de éxito ocultando *"Subir y procesar CSV"*, con resumen (`createdCount`/`updatedCount`), botón **"Listo"** y **"Cargar otro archivo"**.

#### Scenario: Carga CSV con errores de validacion 422 lista errores fila por fila
- **WHEN** `POST /api/v1/admin/merchants/{merchantId}/catalog/csv` responde `HTTP 422` con `rowErrors`
- **THEN** el modal permanece en la vista de formulario mostrando el detalle de cada error con número de fila, columna, valor y motivo

#### Scenario: Importacion CSV exitosa muestra vista de exito y evita doble carga
- **WHEN** el administrador importa un archivo CSV válido y el backend responde `200 OK`
- **THEN** el modal limpia el archivo seleccionado, oculta el botón "Subir y procesar CSV", muestra la vista de éxito con `createdCount` y `updatedCount`, y ofrece "Listo" para cerrar o "Cargar otro archivo" para reiniciar el formulario
