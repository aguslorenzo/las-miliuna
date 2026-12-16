# Tasks

## 1. Limpieza completa de Vercel en el monorepo

- [x] 1.1 Auditar la raíz del repositorio, `frontend/package.json`, `frontend/package-lock.json`, `.gitignore` y `frontend/src/` para confirmar que no existen dependencias (`vercel`, `@vercel/*`), archivos (`vercel.json`, `.vercel/`) ni referencias activas de Vercel, y verificar mediante búsqueda recursiva en el monorepo que no queden rastros en código ni configuración.
- [x] 1.2 Reemplazar las URLs de fixture `https://lasmiliyuna.vercel.app` por `https://lasmiliyuna.pages.dev` en `backend/src/test/java/com/miliuna/api/order/gateway/MercadoPagoRestClientAdapterTest.java` y verificar que `MercadoPagoRestClientAdapterTest` pase en verde con `./gradlew test --tests com.miliuna.api.order.gateway.MercadoPagoRestClientAdapterTest`.

## 2. Preparación de `/frontend` para Cloudflare Pages

- [x] 2.1 Crear `frontend/public/_redirects` con la regla `/* /index.html 200` y verificar que el archivo existe con la sintaxis exacta requerida por Cloudflare Pages.
- [x] 2.2 Endurecer la normalización de `VITE_API_BASE_URL` en `frontend/src/api/client.js` (aplicando `.trim()` antes del fallback a `http://localhost:8080` y removiendo barras finales con `.replace(/\/+$/, "")`) y actualizar `frontend/.env.example` documentando el uso local y en Cloudflare Pages; verificar que `npm run lint` pase sin errores en `/frontend`.
- [x] 2.3 Agregar `<meta name="robots" content="noindex, nofollow" />` dentro de `<head>` en `frontend/index.html` (con comentario indicando que es directiva de staging) y verificar que `frontend/index.html` conserva el formato HTML válido.

## 3. Hardening y preparación de `/backend` para Staging/Demo

- [x] 3.1 Actualizar `backend/src/main/java/com/miliuna/api/common/config/CorsConfig.java` para usar `config.setAllowedOriginPatterns(allowedOrigins)` con los orígenes configurados vía `app.cors.allowed-origins` (`CORS_ALLOWED_ORIGINS`), manteniendo `allowCredentials(true)` y los defaults locales; agregar un test de integración que verifique preflight `OPTIONS` permitido para `https://preview-123.las-miliuna.pages.dev` con patrón `https://*.pages.dev` y rechazado para orígenes no autorizados, y confirmar que el test pasa.
- [x] 3.2 Actualizar `backend/src/main/resources/application.yaml` para mapear `app.seeder.admin-email` a `${ADMIN_EMAIL:${APP_ADMIN_EMAIL:admin@lasmiliyuna.com}}` y `app.seeder.admin-password` a `${ADMIN_PASSWORD:${APP_ADMIN_PASSWORD:AdminMili123!}}`, confirmando que `app.security.jwt.secret` ya lee `${JWT_SECRET:...}`; verificar mediante test o arranque de contexto con propiedades sobreescritas que el administrador inicial y la firma JWT respetan las variables inyectadas.
- [x] 3.3 Agregar `@Profile("demo")` a `backend/src/main/java/com/miliuna/api/order/api/DemoPaymentController.java` y `backend/src/main/java/com/miliuna/api/order/gateway/DemoPaymentGatewayAdapter.java`, actualizar `DemoModeIntegrationTest` con `@ActiveProfiles("demo")` y añadir una prueba que valide que con `app.mercadopago.mode=demo` sin perfil `demo` activo el controlador demo no se registra y responde `404`; verificar ejecutando `./gradlew test --tests "*Demo*"`.
- [x] 3.4 Crear `backend/Dockerfile` (multi-stage build con `eclipse-temurin:21-jdk-alpine` + `./gradlew bootJar --no-daemon -x test` normalizando CRLF, y etapa runtime con `eclipse-temurin:21-jre-alpine`, usuario no root, copia única del fat JAR sin `*-plain.jar`, `EXPOSE 8080` y `MaxRAMPercentage=75.0`) y `backend/.dockerignore` (excluyendo `.gradle/`, `build/`, `bin/`, `.idea/`, `.git/`, `*.env`, `docker-compose.yml`); verificar revisando la sintaxis y estructura de ambos archivos (y ejecutando `docker build` si Docker está disponible).

## 4. Verificación integral del monorepo

- [x] 4.1 Ejecutar `npm run lint` y `npm run build` en `/frontend` y verificar que ambos finalizan con código `0`, que `frontend/dist/_redirects` existe con `/* /index.html 200` y que `frontend/dist/index.html` contiene `<meta name="robots" content="noindex, nofollow" />`.
- [x] 4.2 Ejecutar `./gradlew test` en `/backend` y verificar que toda la suite de tests unitarios e integración (Testcontainers) pasa en verde sin regresiones.
