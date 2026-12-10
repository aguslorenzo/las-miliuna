# Spec Delta

## ADDED Requirements

### Requirement: Flyway V6 Schema Evolution for Merchant Public Profile Fields
La migración `V6__add_merchant_public_profile_fields.sql` MUST ser compatible con `ddl-auto=validate` y agregar en la tabla `merchants` las columnas opcionales (nullable) `public_bio TEXT`, `cover_image_url TEXT`, `location VARCHAR(120)` e `instagram_handle VARCHAR(100)`, sin alterar ni exponer la columna interna `notes`.

#### Scenario: Aplicacion limpia de la migracion V6 y validacion de Hibernate
- **WHEN** la aplicación arranca contra PostgreSQL 16 ejecutando todas las migraciones Flyway hasta `V6__add_merchant_public_profile_fields.sql`
- **THEN** la tabla `merchants` contiene las columnas `public_bio`, `cover_image_url`, `location` e `instagram_handle` admitiendo valores `NULL`, y `hibernate.ddl-auto=validate` completa sin errores
