# Tasks

> Gate cumplido: mockups aprobados el 2026-11-29 (design system revisión 1). Los mockups aprobados (`mockups/*.html` y `mockups/previews/`) son criterio de aceptación de los grupos 1 a 4.

## 1. Base de la sección

- [x] 1.1 Pasar a `styles/components.css`, desde el CSS del mockup, las clases `tabs`, `table-wrap`, `chip` y `dialog`, más las filas de franjas, usando solo tokens (D9). Verificar con `npm run check:reglas` y `npm run build`.
- [x] 1.2 Crear `pages/panel/configuracion/index.ts` con el `h1`, un tablist ARIA con flechas, el fragmento de la URL con `replaceState` (D1) y la carga perezosa por pestaña (D2), y conectarlo como `render` de `configuracion` en `shell.ts`. Testear la pestaña por defecto, la apertura con `#bloqueos`, que cambiar de pestaña no vuelve a llamar a `/api/auth/me` y que la sección ya no muestra "Disponible pronto".
- [x] 1.3 Crear el estado de carga y el error con "Reintentar" para cada panel, y el helper `confirmar` sobre `<dialog>` (D6). Testear la falla de red en la carga y el reintento, y que `confirmar` resuelve `true` o `false`.

## 2. Datos, link y reglas (consultorio)

- [x] 2.1 Pestaña Datos y link: formulario, validación del slug, `PUT` con las reglas tomadas de la copia compartida (D3), 400 por campo, 409 en el slug y vista de solo lectura para `RECEPCION` (D8). Tests de cada escenario del spec.
- [x] 2.2 Link público con el slug guardado, "Copiar link" con `clipboard` y la selección como respaldo (D7). Tests con `navigator.clipboard` simulado, tanto cuando funciona como cuando falla.
- [x] 2.3 Pestaña Reglas: rangos validados, `PUT` con los datos de la copia compartida y texto explicativo del recordatorio. Tests de 24 h (no envía) y 25 h (guarda), y de que guardar las reglas no pisa un nombre recién guardado en Datos.

## 3. Horarios y prestaciones

- [x] 3.1 Función pura `franjasInvalidas` (D4) con tests: superpuestas, contiguas, invertidas e iguales.
- [x] 3.2 Pestaña Horarios: siete días, "Cerrado", agregar y quitar franjas, guardar la semana, marcas por franja, 400 general y solo lectura para `RECEPCION`. Tests de los escenarios del spec.
- [x] 3.3 Pestaña Prestaciones: tabla con "Inactiva", formulario de alta y edición con validación de la duración, 409 en el nombre, desactivar con confirmación, reactivar y solo lectura para `RECEPCION`. Tests de los escenarios del spec.

## 4. Bloqueos

- [x] 4.1 Listado con tipo en español y fecha y hora tomadas del offset (D5), más el estado vacío. Tests con el feriado de Navidad del spec, en un entorno con otra zona horaria del navegador.
- [x] 4.2 Alta con `datetime-local` enviado sin desplazamiento, validación de fin posterior al inicio, aviso de turnos afectados formateados en la zona del consultorio y eliminación con confirmación. Tests: sin afectados, con dos afectados, fin anterior al inicio y eliminación. También que `RECEPCION` puede crear y eliminar.

## 5. Verificación integral

- [x] 5.1 Correr `npm test`, `npm run build` y `npm run check:reglas` en `frontend/` y verificar que todo queda en verde.
- [x] 5.2 Recorrido manual contra el backend local (`bootRun` con perfil `dev` y PostgreSQL nativo, sin Docker), como `ODONTOLOGO` y como `RECEPCION`: editar datos y slug (incluido un 409), copiar el link, guardar el horario, crear, editar, desactivar y reactivar prestaciones, crear un bloqueo que afecte un turno existente y eliminarlo, y guardar reglas. Anotar en el handoff lo que no se pudo probar.
  - Hecho el 2026-11-29 como `ODONTOLOGO`, con una cuenta de prueba local. Se probaron:
    - Slug con 409 y guardado válido, con el link actualizado.
    - Copiar link: el panel no da permiso de portapapeles, así que se vio el respaldo de selección.
    - Horario con una segunda franja persistida.
    - Alta, desactivación y reactivación de prestaciones.
    - Un bloqueo que afecta un turno real: "Mié 02/12/2026 10:00", el turno sigue `RESERVADO`. También su eliminación.
    - Reglas con 24 (rechazada) y con 25 (guardada, sin pisar el slug).
  - No se pudo probar: como `RECEPCION`, porque no hay forma de crear ese usuario hasta US-005; y la edición de una prestación en vivo. Los dos quedan cubiertos por tests.
- [x] 5.3 Verificación visual: capturar cada pestaña a 390×844 y 1440×900 en `mockups/verify/`, compararla con el mockup aprobado, revisar la consola y las requests fallidas, y registrar `Visual verify` en `design.md`.
- [x] 5.4 Escribir el handoff `knowledge-base/entrega/C-09.md` (incluida la reasignación de m3 a m1) y marcar C-09 en `CHANGES.md` al fusionar.

## Workflow follow-up

- Archivar el change en una rama `C-09-archive` con `usage.md` (precedente de C-07 y C-12), después del merge.
