# Mockups C-07: auth y shell del panel

- **Design system**: revisión 1 (`design-system/README.md`). Importa `tokens.css`, `brand.js` y `assets/logo.svg`. El logo sigue siendo provisorio (TBD).
- **Approval**: approved (2026-11-29, by user)
- **Preview**: rendered (2026-11-29) con Edge headless, a 390×844 y 1440×900, más capturas de página completa con todos los estados.

## Pantallas

| Archivo | Ruta | Estados |
|---|---|---|
| `login.html` | `/login` | inicial · enviando · 401 · sesión vencida |
| `registro.html` | `/registro` | inicial · errores por campo · aceptado |
| `verificar-email.html` | `/verificar-email?token=` | verificando · verificado · vencido · inválido |
| `recuperar.html` | `/recuperar` y `/recuperar?token=` | pedir · enviado · nueva contraseña con error · cambiada · link vencido |
| `panel.html` | `/panel/agenda` | ODONTOLOGO sin verificar, sección "Disponible pronto"; menú móvil interactivo (Escape lo cierra; `#menu` lo abre) |
| `panel-estados.html` | `/panel/*` | carga del guard · RECEPCION en Reportes · reenvío confirmado · ADMIN_SAAS |

`mockup.css` es el borrador de `frontend/src/styles/components.css` (design D10). Las clases `.mock-*` son solo para el mockup. `_frame.html` solo sirve para capturar a 390 px, porque Edge headless no achica la ventana por debajo de unos 500 px.

## Cómo verlos

Abrí cualquier `.html` de esta carpeta en el navegador: funciona directo desde el disco, sin servidor. Para ver la versión móvil, usá las herramientas de desarrollo con 390×844.

## Capturas (`previews/`)

`<pantalla>-390.png`, `<pantalla>-1440.png`, `<pantalla>-390-full.png`, `<pantalla>-1440-full.png` y `panel-390-menu.png` (menú abierto).
