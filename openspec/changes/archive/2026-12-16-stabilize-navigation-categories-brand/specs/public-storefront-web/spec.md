# Spec Delta

## ADDED Requirements

### Requirement: Automatic Scroll Reset and Connected Footer Navigation
Al cambiar de ruta principal, al cambiar la categoría (`categorySlug`) o el término de búsqueda (`q`) en `/catalogo`, o al hacer clic explícitamente sobre la ruta actual, la aplicación web MUST desplazar la ventana al inicio superior (`scrollTo(0, 0)`), sin disparar saltos al alternar filtros secundarios (`onlyInStock`, `merchantIds`, `sort`). Los enlaces de navegación del pie de página MUST apuntar a las rutas SPA reales (`/`, `/catalogo`, `/emprendedores`, `/nosotras`).

#### Scenario: Cambio de ruta desde el pie de pagina reinicia el scroll arriba
- **WHEN** un visitante scrollea hasta el pie de página de `/` y hace clic en "Catálogo", "Emprendedores" o "Nosotras"
- **THEN** la aplicación navega a la ruta SPA correspondiente (`/catalogo`, `/emprendedores` o `/nosotras`) y posiciona el scroll en `(0, 0)`

#### Scenario: Clic explicito en la ruta actual reinicia el scroll arriba
- **WHEN** un visitante se encuentra al final de `/` y hace clic en "Inicio" en el pie de página o en el logo del encabezado
- **THEN** la aplicación detecta la navegación explícita sobre la misma ruta y posiciona el scroll en `(0, 0)`

#### Scenario: Cambio de categoria o busqueda en catalogo reinicia el scroll sin afectar filtros secundarios
- **WHEN** un visitante cambia `categorySlug` desde Inicio o envía una nueva búsqueda `q` en `/catalogo`
- **THEN** la ventana se desplaza a `(0, 0)`, mientras que alternar `onlyInStock`, `merchantIds` o `sort` desde el desplegable de filtros preserva la posición actual de scroll

### Requirement: Unified Public Storefront Brand Identity and Document Language
El documento HTML raíz de la aplicación web MUST declarar el idioma `es-AR` y toda referencia visible de marca en la tienda pública, metadatos y textos de interfaz MUST utilizar de forma uniforme el nombre `"Las Miliuna"` sin variantes antiguas.

#### Scenario: Documento raiz y vistas publicas muestran identidad unificada
- **WHEN** un visitante carga la tienda pública web
- **THEN** el elemento raíz HTML declara `lang="es-AR"`, el título y metadatos visibles no contienen variantes antiguas de la marca y todos los textos públicos utilizan `"Las Miliuna"`
