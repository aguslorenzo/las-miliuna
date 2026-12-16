# Design

## Context

Ver `proposal.md` para la motivación y alcance. Al inspeccionar el monorepo actual se observaron los siguientes puntos concretos que condicionan el diseño:

1. **Rastros de Vercel**: No existen `vercel.json`, `.vercel/`, entradas de Vercel en `.gitignore` ni paquetes `@vercel/*` en `frontend/package.json`. Sin embargo, `backend/src/test/java/com/miliuna/api/order/gateway/MercadoPagoRestClientAdapterTest.java` usa `https://lasmiliyuna.vercel.app` como URL de fixture en dos líneas.
2. **Frontend (`/frontend`)**:
   - Vite 8 + React 19 + React Router 7. `frontend/public/` actualmente contiene solo `assets/`, `favicon.svg` e `icons.svg` (sin `_redirects`).
   - `frontend/index.html` no tiene meta tag `robots`.
   - `frontend/src/api/client.js` ya lee `import.meta.env.VITE_API_BASE_URL || "http://localhost:8080"` y elimina barras finales con `.replace(/\/+$/, "")`, aunque no hace `.trim()` previo para espacios accidentales. `frontend/.env.example` ya existe con `VITE_API_BASE_URL=http://localhost:8080`.
3. **Backend (`/backend`)**:
   - `CorsConfig.java` usa `config.setAllowedOrigins(allowedOrigins)` junto con `config.setAllowCredentials(true)`. En Spring Web, `setAllowedOrigins` NO admite patrones wildcard como `https://*.pages.dev` (y con `allowCredentials(true)` rechaza `*`).
   - `application.yaml` ya parametriza `JWT_SECRET` y `CORS_ALLOWED_ORIGINS`, pero para el usuario admin del `DataSeeder` usa `${APP_ADMIN_EMAIL:...}` y `${APP_ADMIN_PASSWORD:...}` en lugar de aceptar `ADMIN_EMAIL` y `ADMIN_PASSWORD`.
   - `DemoPaymentController` y `DemoPaymentGatewayAdapter` usan únicamente `@ConditionalOnProperty(prefix = "app.mercadopago", name = "mode", havingValue = "demo")`, sin `@Profile("demo")`. `DemoModeIntegrationTest` activa propiedades con `@TestPropertySource` pero sin `@ActiveProfiles("demo")`.
   - No existen `backend/Dockerfile` ni `backend/.dockerignore`.

## Goals / Non-Goals

**Goals:**
- Garantizar cero dependencias/configuraciones/referencias operativas de Vercel en el monorepo.
- Habilitar despliegue directo de `/frontend` en Cloudflare Pages con soporte completo de rutas SPA y protección contra indexación de staging.
- Soportar patrones wildcard de CORS (ej. `https://*.pages.dev`) en el backend sin romper credenciales ni el flujo local.
- Endurecer el entorno demo público permitiendo inyectar `ADMIN_EMAIL`, `ADMIN_PASSWORD` y `JWT_SECRET` por entorno y exigiendo `@Profile("demo")` para el simulador de pagos.
- Proveer un `Dockerfile` multi-stage portable y minimalista para `/backend`.

**Non-Goals:**
- Aprovisionar infraestructura cloud real (cuentas de Cloudflare, Render/Railway/Koyeb, DNS o secretos en dashboards externos).
- Modificar el esquema de base de datos, migraciones Flyway o contratos REST de negocio.
- Implementar gestión dinámica de `robots` por entorno en build-time (en esta etapa de staging se fija `noindex, nofollow` en `frontend/index.html`; al salir a producción con dominio propio se retirará en un cambio dedicado).

## Decisions

### 1. CORS con `setAllowedOriginPatterns` en lugar de `setAllowedOrigins`
- **Decisión**: Reemplazar `config.setAllowedOrigins(allowedOrigins)` por `config.setAllowedOriginPatterns(allowedOrigins)` en `CorsConfig.java`, manteniendo la misma propiedad `app.cors.allowed-origins` (`CORS_ALLOWED_ORIGINS`, default `http://localhost:5173,http://localhost:3000`) y `allowCredentials(true)`.
- **Justificación**: `setAllowedOriginPatterns` en Spring Framework soporta tanto orígenes exactos (`http://localhost:5173`, `https://las-miliuna.pages.dev`) como patrones wildcard de subdominio (`https://*.pages.dev`) y es totalmente compatible con `allowCredentials(true)`.
- **Alternativa descartada**: Agregar una segunda propiedad `app.cors.allowed-origin-patterns` duplicaría la configuración de entorno y complicaría despliegues simples en PaaS.

### 2. Fallback encadenado de variables de entorno para credenciales admin
- **Decisión**: En `backend/src/main/resources/application.yaml`, configurar:
  - `admin-email: ${ADMIN_EMAIL:${APP_ADMIN_EMAIL:admin@lasmiliyuna.com}}`
  - `admin-password: ${ADMIN_PASSWORD:${APP_ADMIN_PASSWORD:AdminMili123!}}`
- **Justificación**: Cumple exactamente con los nombres estándar solicitados (`ADMIN_EMAIL`, `ADMIN_PASSWORD`) sin romper entornos o scripts existentes que aún utilicen `APP_ADMIN_EMAIL` / `APP_ADMIN_PASSWORD`, manteniendo además los defaults locales. `DataSeeder` permanece idempotente (crea el usuario si no existe; no pisa contraseñas en bases ya inicializadas).
- **Alternativa descartada**: Renombrar las variables eliminando `APP_ADMIN_*` rompería compatibilidad hacia atrás innecesariamente.

### 3. Doble compuerta (`@Profile("demo")` + `@ConditionalOnProperty`) para el simulador de pagos
- **Decisión**: Agregar `@Profile("demo")` a `DemoPaymentController` y `DemoPaymentGatewayAdapter`, manteniendo `@ConditionalOnProperty(prefix = "app.mercadopago", name = "mode", havingValue = "demo")`. Actualizar `DemoModeIntegrationTest` agregando `@ActiveProfiles("demo")` y añadir una prueba que confirme que con `app.mercadopago.mode=demo` pero sin perfil `demo`, `DemoPaymentController` no se registra y responde `404`.
- **Justificación**: Defensa en profundidad. En producción jamás se activa `SPRING_PROFILES_ACTIVE=demo`; incluso si alguien configurara erróneamente `MP_MODE=demo`, ni el endpoint simulador ni la pasarela simulada se instancian. Además, en entornos demo reales basta con activar `SPRING_PROFILES_ACTIVE=demo` porque `application-demo.yaml` ya define `app.demo.enabled: true` y `app.mercadopago.mode: demo`.
- **Alternativa descartada**: Reemplazar `@ConditionalOnProperty` solo por `@Profile("demo")` impediría desactivar selectivamente el modo demo de MercadoPago dentro del perfil demo si se quisiera probar el sandbox real de MP con datos seed demo.

### 4. Multi-stage `backend/Dockerfile` con Gradle Wrapper y Eclipse Temurin 21 Alpine
- **Decisión**:
  - **Etapa 1 (`builder`)**: `eclipse-temurin:21-jdk-alpine` usando el Gradle Wrapper del repositorio (`./gradlew bootJar --no-daemon -x test`) con cacheo de capas separado (`gradle/`, `gradlew`, `build.gradle.kts`, `settings.gradle.kts` antes de `src/`). Se normalizan finales de línea CRLF (`sed -i 's/\r$//' gradlew`) y permisos (`chmod +x gradlew`) para evitar fallos cuando se construye desde Windows.
  - **Etapa 2 (`runtime`)**: `eclipse-temurin:21-jre-alpine`, usuario y grupo no root (`appuser`), copia única del fat JAR (`build/libs/*.jar` excluyendo `*-plain.jar` o desactivando plain jar / copiando el ejecutable), `EXPOSE 8080`, `ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]`.
  - **`backend/.dockerignore`**: Excluye `.gradle/`, `build/`, `bin/`, `.idea/`, `*.iml`, `.git/`, `*.env`, `.env*`, `docker-compose.yml`.
- **Justificación**: Usar `./gradlew` garantiza exactamente la versión de Gradle del proyecto; `eclipse-temurin:21-jre-alpine` minimiza la superficie de ataque y el tamaño de imagen; `MaxRAMPercentage=75.0` evita OOM kills en contenedores pequeños de PaaS (512 MB–1 GB).
- **Alternativa descartada**: Imagen `gradle:8-jdk21-alpine` sin wrapper podría divergir de la versión declarada en `gradle-wrapper.properties`.

### 5. Frontend SPA fallback y normalización defensiva de `VITE_API_BASE_URL`
- **Decisión**:
  - Crear `frontend/public/_redirects` con `/* /index.html 200` (Vite copia automáticamente `public/*` a `dist/`).
  - En `frontend/src/api/client.js`, aplicar `.trim()` a `import.meta.env.VITE_API_BASE_URL` antes del fallback a `DEFAULT_API_BASE_URL` y luego `.replace(/\/+$/, "")`.
  - En `frontend/index.html`, agregar `<meta name="robots" content="noindex, nofollow" />` en `<head>`.
  - En `frontend/.env.example`, documentar ejemplo local y nota de uso en Cloudflare Pages.

## Risks / Trade-offs

- **[Riesgo] `robots noindex, nofollow` olvidado al pasar a producción** → Mitigación: Documentar explícitamente en `frontend/index.html` con un comentario que es una directiva de staging/demo que deberá retirarse al configurar el dominio productivo.
- **[Riesgo] `gradlew` con CRLF en Windows rompe `docker build`** → Mitigación: El `Dockerfile` ejecuta `sed -i 's/\r$//' gradlew && chmod +x gradlew` antes de invocar `./gradlew`.
- **[Riesgo] `bootJar` genera `*-plain.jar` junto al fat JAR** → Mitigación: En el `Dockerfile` filtrar explícitamente el fat JAR (por ejemplo copiando el `.jar` excluyendo `*-plain.jar` o pasando `-P` / removiendo `*-plain.jar` en la etapa `builder` antes del `COPY`).
- **[Riesgo] Variables `ADMIN_EMAIL` / `ADMIN_PASSWORD` cambiadas después del primer deploy** → Mitigación: `DataSeeder` solo crea el usuario si el email no existe; si se cambia `ADMIN_EMAIL` en una DB existente se creará un nuevo admin sin borrar el anterior. Documentar que en staging conviene definir las variables antes del primer arranque sobre una DB limpia.

## Migration Plan

1. **Frontend (Cloudflare Pages)**:
   - Conectar el repositorio con Root directory `frontend`, Build command `npm run build`, Build output directory `dist`.
   - Configurar variable de entorno `VITE_API_BASE_URL` apuntando a la URL HTTPS del backend staging (sin barra final, aunque el cliente la normaliza).
2. **Backend (Render / Koyeb / Railway / VPS con Docker)**:
   - Apuntar el build Docker al directorio `backend` (`backend/Dockerfile`).
   - Configurar PostgreSQL 16 y variables de entorno: `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `SPRING_PROFILES_ACTIVE=demo` (solo en staging/demo), `CORS_ALLOWED_ORIGINS=https://*.pages.dev,https://<tu-proyecto>.pages.dev`, `APP_CHECKOUT_FRONTEND_BASE_URL=https://<tu-proyecto>.pages.dev`, `JWT_SECRET` (mínimo 32 bytes aleatorios), `ADMIN_EMAIL` y `ADMIN_PASSWORD` fuertes.
3. **Rollback**: Revertir el commit de despliegue en git; al no haber cambios de esquema ni migraciones Flyway, el rollback es inmediato y sin pérdida de datos.
