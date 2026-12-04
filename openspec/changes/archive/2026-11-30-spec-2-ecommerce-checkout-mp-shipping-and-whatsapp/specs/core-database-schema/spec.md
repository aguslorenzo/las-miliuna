# core-database-schema Specification (Delta)

## ADDED Requirements

### Requirement: Flyway V3 Schema Evolution for Shipping Patterns, MercadoPago Fields, Access Token, and Ledger Idempotency
El sistema MUST ejecutar `V3__add_checkout_shipping_patterns_and_mp_fields.sql` compatible con `ddl-auto=validate`, agregando `zip_code_patterns` y `priority` en `shipping_zones`, `whatsapp_phone` en `stores`, `mp_preference_id`, `mp_payment_id` (`UNIQUE(store_id, mp_payment_id)`), `public_access_token` y `paid_at` en `orders`, y el índice único parcial `uq_ledger_order_merchant_sale` en `merchant_ledger_entries`.

#### Scenario: Aplicacion exitosa de migracion V3 y validacion de Hibernate
- **WHEN** la aplicación Spring Boot inicia sobre una base de datos PostgreSQL 16 con `V1` y `V2` aplicadas
- **THEN** Flyway ejecuta `V3__add_checkout_shipping_patterns_and_mp_fields.sql` sin errores y Hibernate valida que `Store`, `ShippingZone`, `Order` y `MerchantLedgerEntry` coinciden exactamente con el esquema (`ddl-auto=validate`)

#### Scenario: Rechazo de mp_payment_id duplicado dentro de la misma tienda
- **WHEN** dos órdenes distintas de la misma tienda intentan persistir el mismo `mp_payment_id` no nulo
- **THEN** PostgreSQL rechaza la operación violando la restricción única `uq_orders_store_mp_payment_id`

#### Scenario: Rechazo de doble asiento SALE_CREDIT para la misma orden y emprendedor
- **WHEN** se intenta insertar un segundo registro en `merchant_ledger_entries` con el mismo `order_id` no nulo, el mismo `merchant_id` y `entry_type = 'SALE_CREDIT'`
- **THEN** PostgreSQL aborta la inserción violando el índice único parcial `uq_ledger_order_merchant_sale`

#### Scenario: Inicializacion del telefono de WhatsApp de la tienda por defecto en el DataSeeder
- **WHEN** el `DataSeeder` se ejecuta al iniciar la aplicación con `app.seeder.store-whatsapp-phone` configurado
- **THEN** la tienda por defecto `"las-mili-y-una"` queda persistida con su `whatsapp_phone` poblado de forma idempotente
