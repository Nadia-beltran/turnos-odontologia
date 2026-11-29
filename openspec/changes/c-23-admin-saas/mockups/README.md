# Mockup C-23: administración del SaaS

- **Design system**: revisión 1 (`design-system/README.md`). Importa `tokens.css`, `brand.js`, `assets/logo.svg` y los estilos reales del frontend (`base.css`, `components.css`, que salieron de los mockups aprobados de C-07).
- **Approval**: no requerido. Decisión del equipo (2026-11-29): `/admin` es una página interna, el mockup queda como referencia y se revisa en el PR sin bloquear la implementación (design, pregunta abierta 1).
- **Preview**: `previews/admin-390.png`, `admin-390-full.png`, `admin-1440.png` y `admin-1440-full.png` (Edge headless, tarea 3.1).

## Pantallas

| Archivo | Ruta | Estados |
|---|---|---|
| `admin.html` | `/admin` | principal con aviso de cuota al 80 % y aviso de éxito · confirmación de suspensión · cuota agotada · sin consultorios · carga y error |

`admin.css` es el borrador de `frontend/src/pages/admin/admin.css` (design D6): tabla, `kpi` y `chip` tomados de `design-system/components.html`, solo con tokens. Las clases `.mock-*` son solo para el mockup.

Las horas se muestran en la zona `America/Argentina/Buenos_Aires`, no en UTC.

Sin datos de pacientes (RN-SG-03): la pantalla muestra solo datos del consultorio y números agregados. Todos los datos son ficticios.

## Cómo verlo

Abrí `admin.html` en el navegador directo desde el disco, sin servidor. Para la versión móvil usá las herramientas de desarrollo a 390×844 (la tabla se desplaza en horizontal dentro de `.table-wrap`).
