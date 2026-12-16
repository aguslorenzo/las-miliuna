# Proposal

## Why

El monorepo (`/frontend` + `/backend`) necesita quedar completamente libre de rastros de Vercel y preparado para desplegarse en **Cloudflare Pages** junto con un entorno de staging/demo público seguro en la nube (PaaS o VPS con Docker). Actualmente el frontend carece de fallback SPA para Cloudflare Pages (`_redirects`) y de bloqueo de indexación en staging, mientras que el backend no soporta patrones wildcard en CORS (como `https://*.pages.dev`), restringe el simulador de pagos únicamente por propiedad en lugar de exigir también `@Profile("demo")`, utiliza nombres de entorno `APP_ADMIN_*` en lugar de aceptar `ADMIN_EMAIL`/`ADMIN_PASSWORD` y no cuenta con un `Dockerfile` listo para desplegar.

## What Changes

- **Limpieza completa de Vercel en el monorepo**:
  - Auditar raíz y `/frontend` (`package.json`, `package-lock.json`, `.gitignore`, archivos de configuración y documentación) confirmando ausencia de dependencias o artefactos de Vercel.
  - Reemplazar las URLs de fixture que aún referencian `*.vercel.app` en `backend/src/test/java/com/miliuna/api/order/gateway/MercadoPagoRestClientAdapterTest.java` por una URL alineada a Cloudflare Pages (`https://lasmiliyuna.pages.dev`).
- **Preparación de `/frontend` para Cloudflare Pages**:
  - Agregar `frontend/public/_redirects` con `/* /index.html 200` para soportar rutas SPA de React Router en recargas y enlaces directos.
  - Verificar y endurecer la normalización de `VITE_API_BASE_URL` en `frontend/src/api/client.js` (espacios en blanco, barra final y fallback local `http://localhost:8080`) y actualizar `frontend/.env.example` documentando uso local y staging.
  - Agregar `<meta name="robots" content="noindex, nofollow" />` en `frontend/index.html` para evitar la indexación de URLs temporales `.pages.dev` con datos demo.
- **Preparación y hardening básico de `/backend` para staging/demo**:
  - Actualizar `CorsConfig.java` para utilizar `allowedOriginPatterns` con los valores de `app.cors.allowed-origins` (`CORS_ALLOWED_ORIGINS`), soportando patrones como `https://*.pages.dev` y orígenes exactos junto con `allowCredentials(true)`.
  - Actualizar `application.yaml` para aceptar `ADMIN_EMAIL` y `ADMIN_PASSWORD` (manteniendo compatibilidad hacia atrás con `APP_ADMIN_EMAIL` / `APP_ADMIN_PASSWORD` y defaults locales) y verificar `JWT_SECRET` configurable por entorno.
  - Restringir `DemoPaymentController` y `DemoPaymentGatewayAdapter` estrictamente con `@Profile("demo")` además de `@ConditionalOnProperty(prefix = "app.mercadopago", name = "mode", havingValue = "demo")`, actualizando los tests de integración demo para validar este aislamiento.
  - Crear `backend/Dockerfile` (multi-stage build con Gradle + `eclipse-temurin:21-jre-alpine`, usuario no root) y `backend/.dockerignore`.
- **Verificación integral**:
  - Validar `npm run lint` y `npm run build` en `/frontend` comprobando que `dist/_redirects` se incluya en el artefacto final.
  - Validar `./gradlew test` en `/backend` asegurando que toda la suite (incluyendo tests de CORS con patrones y aislamiento `@Profile("demo")`) pase en verde.

## Capabilities

### New Capabilities
- `deployment-and-staging-hardening`: Define los requisitos de despliegue del frontend en Cloudflare Pages (routing SPA `_redirects`, bloqueo de indexación `noindex, nofollow`, configuración limpia de `VITE_API_BASE_URL`), higiene sin rastros de Vercel, parametrización segura de credenciales iniciales (`ADMIN_EMAIL`, `ADMIN_PASSWORD`, `JWT_SECRET`) y empaquetado Docker multi-stage del backend.

### Modified Capabilities
- `auth-and-tenant-context`: Extiende el requisito de configuración CORS para soportar patrones de origen (`allowedOriginPatterns`, ej. `https://*.pages.dev`) vía `CORS_ALLOWED_ORIGINS` manteniendo `allowCredentials(true)` y defaults locales.
- `demo-environment-and-payment-simulator`: Endurece el aislamiento del simulador de pagos y la pasarela demo exigiendo `@Profile("demo")` además de `app.mercadopago.mode=demo` para impedir su exposición accidental fuera del perfil demo.

## Impact

- **Frontend**: `frontend/public/_redirects` (nuevo), `frontend/index.html`, `frontend/src/api/client.js`, `frontend/.env.example`.
- **Backend**: `backend/Dockerfile` (nuevo), `backend/.dockerignore` (nuevo), `backend/src/main/resources/application.yaml`, `backend/src/main/java/com/miliuna/api/common/config/CorsConfig.java`, `backend/src/main/java/com/miliuna/api/order/api/DemoPaymentController.java`, `backend/src/main/java/com/miliuna/api/order/gateway/DemoPaymentGatewayAdapter.java`.
- **Tests**: `backend/src/test/java/com/miliuna/api/order/gateway/MercadoPagoRestClientAdapterTest.java`, `backend/src/test/java/com/miliuna/api/DemoModeIntegrationTest.java`, `backend/src/test/java/com/miliuna/api/DemoEndpointDisabledInLiveModeIntegrationTest.java`, y nuevos tests de CORS con patrones wildcard y aislamiento de perfil demo.
- **Sin cambios en esquema de base de datos ni contratos HTTP existentes**: No requiere migraciones Flyway ni rompe compatibilidad con variables `APP_ADMIN_EMAIL` / `APP_ADMIN_PASSWORD`.
