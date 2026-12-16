# deployment-and-staging-hardening Specification

## Purpose

Define los requisitos de despliegue del frontend en Cloudflare Pages, la limpieza de artefactos de Vercel en el monorepo, la configuración segura de secretos y credenciales iniciales por variables de entorno y la contenerización multi-stage del backend para entornos staging y demo en la nube.

## Requirements

### Requirement: Repository Free of Vercel Vendor Residue
El monorepo (raíz, `/frontend` y `/backend` en código fuente y tests activos) MUST permanecer libre de dependencias, archivos de configuración y referencias operativas de Vercel (`vercel.json`, `.vercel/`, paquetes `@vercel/*` o `vercel`, y URLs `*.vercel.app` en código o tests activos).

#### Scenario: Auditoría del monorepo no encuentra artefactos ni dependencias de Vercel
- **WHEN** se inspeccionan la raíz del repositorio, `frontend/package.json`, `frontend/package-lock.json`, `.gitignore` y el código fuente/tests de `/frontend` y `/backend`
- **THEN** no existen archivos `vercel.json` ni directorios `.vercel/`, no hay dependencias de Vercel instaladas ni URLs `*.vercel.app` en código o tests activos

### Requirement: Cloudflare Pages SPA Routing Fallback
El frontend MUST incluir `frontend/public/_redirects` con la regla `/* /index.html 200` y empaquetar dicho archivo en la raíz de `frontend/dist/` al ejecutar el build de producción, de modo que cualquier ruta SPA (`/catalogo`, `/emprendedores`, `/admin/*`, etc.) resuelva sin `404`.

#### Scenario: Build de producción incluye regla de fallback SPA para Cloudflare Pages
- **WHEN** se ejecuta `npm run build` en `/frontend`
- **THEN** el archivo `frontend/dist/_redirects` existe y contiene la regla `/* /index.html 200`

### Requirement: Staging Search Engine Indexing Block
El documento HTML principal del frontend (`frontend/index.html`) MUST incluir `<meta name="robots" content="noindex, nofollow" />` dentro de `<head>` para impedir que los motores de búsqueda indexen despliegues de staging o demo en `.pages.dev`.

#### Scenario: Documento HTML compilado incluye directiva noindex y nofollow
- **WHEN** se inspecciona `frontend/index.html` y el `frontend/dist/index.html` generado por el build
- **THEN** ambos contienen `<meta name="robots" content="noindex, nofollow" />` dentro del elemento `<head>`

### Requirement: Normalized Frontend API Base URL Configuration
El cliente HTTP del frontend MUST leer `VITE_API_BASE_URL` eliminando espacios externos y barras finales redundantes, usando `http://localhost:8080` como valor por defecto cuando la variable no esté definida o esté vacía, y `frontend/.env.example` MUST documentar la variable `VITE_API_BASE_URL`.

#### Scenario: Variable VITE_API_BASE_URL con barra final se normaliza correctamente
- **WHEN** `VITE_API_BASE_URL` se define con barra final (por ejemplo `https://api-staging.ejemplo.com/`)
- **THEN** el cliente HTTP construye las URLs de peticiones sin doble barra (por ejemplo `https://api-staging.ejemplo.com/api/v1/...`)

#### Scenario: Desarrollo local sin variable definida usa localhost por defecto
- **WHEN** `VITE_API_BASE_URL` no está definida o está vacía
- **THEN** el cliente HTTP utiliza `http://localhost:8080` como URL base

### Requirement: Environment-Overridable Admin Seed Credentials and JWT Secret
El backend MUST permitir sobreescribir mediante variables de entorno el secreto de firma JWT (`JWT_SECRET`) y las credenciales del administrador inicial (`ADMIN_EMAIL` y `ADMIN_PASSWORD`), manteniendo compatibilidad hacia atrás con `APP_ADMIN_EMAIL` y `APP_ADMIN_PASSWORD` y valores por defecto únicamente para desarrollo local.

#### Scenario: Arranque con credenciales administrativas y secreto JWT inyectados por entorno
- **WHEN** el backend arranca con una base de datos limpia y las variables `ADMIN_EMAIL`, `ADMIN_PASSWORD` y `JWT_SECRET` configuradas
- **THEN** el administrador inicial se crea con el email y contraseña provistos por entorno y los tokens emitidos en `POST /api/v1/auth/login` se firman con `JWT_SECRET`

#### Scenario: Arranque local sin variables de entorno usa valores por defecto
- **WHEN** el backend arranca sin definir `ADMIN_EMAIL`, `ADMIN_PASSWORD` ni `JWT_SECRET`
- **THEN** el sistema utiliza los valores por defecto de desarrollo local y mantiene compatibilidad si se definen `APP_ADMIN_EMAIL` o `APP_ADMIN_PASSWORD`

### Requirement: Production-Ready Multi-Stage Backend Container Image
El directorio `/backend` MUST proveer un `Dockerfile` multi-stage que compile el artefacto Spring Boot con Gradle y ejecute la aplicación sobre `eclipse-temurin:21-jre-alpine` con usuario no root y puerto configurable vía `PORT`, acompañado de `backend/.dockerignore` para excluir archivos de build y desarrollo locales.

#### Scenario: Artefactos Docker del backend cumplen estructura multi-stage y contexto limpio
- **WHEN** se inspeccionan `backend/Dockerfile` y `backend/.dockerignore`
- **THEN** `backend/Dockerfile` compila con Gradle en etapa de build y copia únicamente el JAR ejecutable a una etapa final `eclipse-temurin:21-jre-alpine` con usuario no root, y `backend/.dockerignore` excluye `.gradle`, `build`, `.git` y archivos de entorno locales
