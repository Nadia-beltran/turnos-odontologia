# Mockups C-09: configuración del consultorio

- **Design system**: revisión 1 (`design-system/README.md`). Importa `tokens.css`, `brand.js` y `assets/logo.svg`. El logo sigue siendo provisorio (TBD).
- **Estilos**: usan los estilos reales del frontend (`frontend/src/styles/base.css` y `components.css`, de C-07). `mockup.css` tiene solo los componentes nuevos (pestañas, tabla que pasa a tarjetas, franjas, chips neutros, solo lectura, diálogo y botón de peligro) y es el borrador que pasa a `components.css` (design D9). Las clases `.mock-*` son solo para el mockup.
- **Approval**: approved (2026-11-29, by user)
- **Preview**: rendered (2026-11-29) con Edge headless, a 390×844 y 1440×900, más capturas largas.

## Pantallas

| Archivo | Ruta | Estados |
|---|---|---|
| `configuracion.html#datos` | `/panel/configuracion` | Link público con "Copiar link" y formulario de datos con slug |
| `configuracion.html#horarios` | `/panel/configuracion#horarios` | Semana con dos franjas el lunes, y sábado y domingo cerrados |
| `configuracion.html#prestaciones` | `/panel/configuracion#prestaciones` | Tabla (tarjetas en el celular), incluida una inactiva con "Reactivar" |
| `configuracion.html#bloqueos` | `/panel/configuracion#bloqueos` | Formulario de alta y lista con Otro, Feriado y Vacaciones |
| `configuracion.html#reglas` | `/panel/configuracion#reglas` | Las tres reglas con sus rangos y la explicación del recordatorio |
| `configuracion-estados.html` | `/panel/configuracion` | Guardado, link copiado y sin portapapeles, slug 409, guardando, franjas superpuestas e invertidas, horario guardado, alta de prestación con duración inválida, nombre 409, diálogo de desactivar, bloqueo con turnos afectados y sin ellos, fin anterior al inicio, diálogo de eliminar, sin bloqueos, Recepción en solo lectura (datos y horarios), cargando, error con "Reintentar" y 403 |

En `configuracion.html` las pestañas funcionan con clic o con las flechas ← y →, y cambian el fragmento de la URL.

**Placeholders**:
- `https://turnos.example`: el origen real sale de la página (PA-08, dominio propio).
- Nombres y turnos: son de ejemplo.

`_frame.html` solo sirve para capturar a 390 px.

## Cómo verlos

Abrí cualquier `.html` de esta carpeta en el navegador: funciona directo desde el disco, sin servidor. Para ver la versión móvil, usá las herramientas de desarrollo con 390×844.

## Capturas (`previews/`)

- `<pestaña>-390.png`, `<pestaña>-1440.png`, `<pestaña>-390-full.png` y `<pestaña>-1440-full.png` para cada pestaña: `datos`, `horarios`, `prestaciones`, `bloqueos` y `reglas`.
- `estados-390-full.png` y `estados-1440-full.png`.
