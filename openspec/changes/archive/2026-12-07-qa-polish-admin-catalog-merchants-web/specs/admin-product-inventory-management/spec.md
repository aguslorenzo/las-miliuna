# Spec Delta

## MODIFIED Requirements

### Requirement: Paginated Admin Product Listing with Stock Traffic Light Calculation
El sistema MUST proveer `GET /api/v1/admin/products` (`ROLE_ADMIN`) paginado y filtrable por `merchantId`, `categoryId`, `isActive`, `stockSemaphore` (`RED`, `YELLOW`, `GREEN`), `imageStatus` (`NONE`, `PENDING_APPROVAL`, `APPROVED`) y búsqueda `q` (insensible a mayúsculas y tildes sobre `sku` o `name`), incluyendo en cada DTO el campo calculado `stockSemaphore`: `RED` si `stock_available == 0`, `YELLOW` si `0 < stock_available <= low_stock_threshold` y `GREEN` si `stock_available > low_stock_threshold`.

#### Scenario: Calculo del semaforo de stock en el listado administrativo
- **WHEN** el administrador consulta `GET /api/v1/admin/products` y existen tres productos con `low_stock_threshold = 2` y `stock_available` igual a `0`, `2` y `5` respectivamente
- **THEN** los DTOs devuelven `stockSemaphore` igual a `"RED"`, `"YELLOW"` y `"GREEN"` respectivamente

#### Scenario: Filtrado por stockSemaphore e imageStatus en el listado administrativo
- **WHEN** el administrador consulta `GET /api/v1/admin/products?stockSemaphore=YELLOW&imageStatus=PENDING_APPROVAL`
- **THEN** el sistema devuelve únicamente productos cuya disponibilidad cumple `0 < stock_available <= low_stock_threshold` y cuyo `image_status` es `"PENDING_APPROVAL"`

#### Scenario: Busqueda administrativa insensible a tildes
- **WHEN** existe un producto llamado `"Taza Cerámica Artesanal"` y el administrador consulta `GET /api/v1/admin/products?q=ceramica` (o `q=Cerámica`)
- **THEN** el sistema incluye el producto en los resultados independientemente de las tildes
