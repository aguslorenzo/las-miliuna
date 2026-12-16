# Spec Delta

## ADDED Requirements

### Requirement: Unified Admin Brand Identity and Default Store Name Synchronization
Toda referencia visible de marca en `/login`, el shell `/admin/**`, las plantillas operativas de WhatsApp y la documentación OpenAPI MUST usar `"Las Miliuna"`. Al iniciar el backend, el nombre por defecto de la tienda MUST ser `"Las Miliuna"`, actualizando la tienda existente del `default-store-slug` solo si su nombre actual es exactamente `"Las Mili y Una"`, sin alterar el `slug` ni nombres personalizados.

#### Scenario: Login, shell administrativo y mensajes operativos muestran marca unificada
- **WHEN** un administrador abre `/login`, navega por el shell `/admin/**` o genera enlaces de WhatsApp desde órdenes, POS o cuotas mensuales
- **THEN** todos los títulos, textos alternativos de marca, nombre de tienda de respaldo y mensajes de WhatsApp utilizan `"Las Miliuna"` sin variantes antiguas

#### Scenario: Seeder sincroniza tienda legacy sin alterar slug ni nombres personalizados
- **WHEN** el backend inicia contra una base de datos existente cuya tienda del `default-store-slug` tiene `name = "Las Mili y Una"`
- **THEN** el proceso de inicialización actualiza únicamente `name` a `"Las Miliuna"` preservando `slug = "las-mili-y-una"`, mientras que si `name` tiene otro valor personalizado lo deja intacto
