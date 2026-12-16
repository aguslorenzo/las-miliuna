# admin-auth-and-shell-web Specification

## Purpose

Define la autenticación administrativa basada en JWT en la aplicación web (`/login`, persistencia de sesión, protección de rutas `/admin/**` y manejo global de expiración `401`), la separación visual entre el shell público y el panel de administración, la barra superior con switch de modo operativo sincronizado y la navegación lateral del panel.

## Requirements

### Requirement: Admin Login Flow and Session Hydration
La ruta `/login` MUST presentar el formulario de inicio de sesión administrativo (correo electrónico y contraseña, sin enlaces muertos) conectado a `POST /api/v1/auth/login`. Al autenticarse correctamente, el sistema MUST persistir el JWT en `localStorage`, hidratar el usuario con `GET /api/v1/auth/me` y redirigir a `/admin`. Si ya existe sesión `ADMIN` válida, MUST redirigir automáticamente a `/admin`.

#### Scenario: Inicio de sesion administrativo exitoso redirige al panel
- **WHEN** un usuario administrador ingresa credenciales válidas en `/login` y envía el formulario
- **THEN** el sistema invoca `POST /api/v1/auth/login`, almacena el token JWT, actualiza la sesión autenticada y redirige a `/admin`

#### Scenario: Credenciales invalidas muestran error ProblemDetail sin recargar ni redirigir
- **WHEN** el usuario envía credenciales incorrectas en `/login` y el backend responde `HTTP 401 Unauthorized` con `ProblemDetail`
- **THEN** el cliente HTTP excluye `POST /api/v1/auth/login` del handler global de cierre de sesión y la pantalla muestra el mensaje de error en español en el formulario

#### Scenario: Hidratacion de sesion al recargar la aplicacion
- **WHEN** el navegador recarga una ruta protegida `/admin/**` teniendo un JWT guardado en `localStorage`
- **THEN** el contexto de autenticación invoca `GET /api/v1/auth/me` con `Authorization: Bearer <token>` antes de decidir el acceso, manteniendo al usuario en la ruta si el token es válido y el rol es `ADMIN`

### Requirement: Protected Admin Routes and Global Unauthorized Handling
Todas las rutas bajo `/admin/**` MUST exigir sesión autenticada con rol `ADMIN`, redirigiendo a `/login` en caso contrario. Toda solicitud autenticada que reciba `HTTP 401 Unauthorized` (excepto `POST /api/v1/auth/login`) MUST limpiar el JWT persistido y el estado de sesión local, delegando la redirección a `/login` únicamente cuando el usuario se encuentre bajo `/admin/**` (sin redirigir desde rutas públicas).

#### Scenario: Acceso anonimo a ruta administrativa redirige a login
- **WHEN** un visitante sin sesión activa navega directamente a `/admin` o `/admin/ordenes`
- **THEN** el guard de rutas administrativas redirige a `/login` sin renderizar el shell administrativo

#### Scenario: Expiracion de token dentro de rutas administrativas cierra sesion y redirige
- **WHEN** una solicitud hacia `/api/v1/admin/**` o `/api/v1/auth/me` responde `HTTP 401 Unauthorized` mientras el usuario está bajo `/admin/**`
- **THEN** el sistema elimina el token de `localStorage`, limpia el estado de sesión y `ProtectedAdminRoute` redirige a `/login`

#### Scenario: Token vencido en ruta publica limpia sesion sin expulsar al visitante
- **WHEN** existe un JWT expirado en `localStorage`, el usuario navega por la tienda pública (`/`) y la hidratación `GET /api/v1/auth/me` responde `HTTP 401 Unauthorized`
- **THEN** el sistema limpia el token y el estado de autenticación sin redirigir a `/login`, permitiendo continuar navegando la tienda pública normalmente

### Requirement: Public and Admin Layout Isolation
Las rutas de la tienda pública MUST renderizarse dentro de un layout público con banner de estado operativo y overlays del carrito/checkout, mientras que `/login` y `/admin/**` MUST renderizarse aisladas sin mostrar el banner público ni el carrito.

#### Scenario: Panel administrativo aislado de overlays publicos
- **WHEN** un administrador navega por `/login` o `/admin/**` con la tienda en modo `POS_OPEN_WEB_PAUSED`
- **THEN** no se renderiza el banner público de tienda pausada ni el drawer/modal de carrito de compras

### Requirement: Admin Shell and Operational Mode Switch
El shell administrativo (`/admin/**`) MUST mostrar una barra superior en color magenta de marca con botón hamburguesa, logo, switch interactivo de modo operativo conectado a `PATCH /api/v1/admin/store/operational-mode`, enlace "Ver tienda" en nueva pestaña, correo del usuario autenticado y botón "Cerrar sesión". El menú lateral colapsable MUST enlazar a `/admin`, `/admin/pos`, `/admin/ordenes`, `/admin/catalogo`, `/admin/emprendedores`, `/admin/cuenta-corriente` y `/admin/envios`.

#### Scenario: Alternancia del modo operativo sincroniza el estado global de tienda
- **WHEN** el administrador activa el switch de modo operativo en la barra superior para pasar a `POS_OPEN_WEB_PAUSED`
- **THEN** el sistema invoca `PATCH /api/v1/admin/store/operational-mode`, actualiza inmediatamente el contexto global de estado de la tienda con la respuesta y refleja visualmente el modo "Local Físico Abierto - Web Pausada"

#### Scenario: Cierre de sesion desde la barra superior
- **WHEN** el administrador hace clic en "Cerrar sesión"
- **THEN** el sistema elimina el JWT de `localStorage`, limpia el contexto de autenticación y redirige a `/login`

#### Scenario: Navegacion hacia secciones futuras del panel
- **WHEN** el administrador selecciona una sección de Front Specs 3 o 4 en el menú lateral (por ejemplo `/admin/pos` o `/admin/ordenes`)
- **THEN** el shell permanece intacto y muestra una vista placeholder prolija indicando que el módulo estará disponible próximamente

### Requirement: Unified Admin Brand Identity and Default Store Name Synchronization
Toda referencia visible de marca en `/login`, el shell `/admin/**`, las plantillas operativas de WhatsApp y la documentación OpenAPI MUST usar `"Las Miliuna"`. Al iniciar el backend, el nombre por defecto de la tienda MUST ser `"Las Miliuna"`, actualizando la tienda existente del `default-store-slug` solo si su nombre actual es exactamente `"Las Mili y Una"`, sin alterar el `slug` ni nombres personalizados.

#### Scenario: Login, shell administrativo y mensajes operativos muestran marca unificada
- **WHEN** un administrador abre `/login`, navega por el shell `/admin/**` o genera enlaces de WhatsApp desde órdenes, POS o cuotas mensuales
- **THEN** todos los títulos, textos alternativos de marca, nombre de tienda de respaldo y mensajes de WhatsApp utilizan `"Las Miliuna"` sin variantes antiguas

#### Scenario: Seeder sincroniza tienda legacy sin alterar slug ni nombres personalizados
- **WHEN** el backend inicia contra una base de datos existente cuya tienda del `default-store-slug` tiene `name = "Las Mili y Una"`
- **THEN** el proceso de inicialización actualiza únicamente `name` a `"Las Miliuna"` preservando `slug = "las-mili-y-una"`, mientras que si `name` tiene otro valor personalizado lo deja intacto
