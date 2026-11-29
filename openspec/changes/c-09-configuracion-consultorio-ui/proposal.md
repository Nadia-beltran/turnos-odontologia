# Proposal

## Why

La API de configuración (C-08) ya está fusionada, pero en el panel la sección Configuración todavía muestra "Disponible pronto". Sin pantallas, el odontólogo no puede publicar su link, ajustar horarios ni prestaciones, ni cargar feriados. Esta sección es la base de la agenda (C-13), que depende de C-09.

## What Changes

- La sección `/panel/configuracion` del shell pasa a tener contenido real, organizado en cinco pestañas:
  - **Datos y link**: nombre, email de contacto, teléfono, dirección y slug. Muestra el link público `<origen>/c/<slug>` con un botón "Copiar link". Un slug repetido (409) o mal formado (400) se marca en el campo.
  - **Horarios**: franjas por día de la semana (lunes a domingo). Se pueden agregar y quitar varias franjas por día, y la semana completa se guarda de una vez. El frontend avisa de franjas superpuestas o con el fin antes del inicio antes de enviar, y también muestra el 400 de la API.
  - **Prestaciones**: tabla con nombre, duración, "Reserva online" y estado. Formulario de alta y edición (duración de 5 a 480 min en múltiplos de 5). Permite desactivar y reactivar una prestación.
  - **Bloqueos y feriados**: lista de bloqueos con tipo, inicio, fin y motivo, alta y eliminación. Si el alta devuelve turnos afectados, la pantalla los lista y aclara que no se cancelaron (RN-AG-06).
  - **Reglas**: anticipación mínima, horizonte de reserva y horas del recordatorio (mínimo 25 h, RN-NO-02).
- Permisos según la matriz RBAC:
  - `ODONTOLOGO` edita todo.
  - `RECEPCION` ve Datos, Horarios, Prestaciones y Reglas en solo lectura, y gestiona los Bloqueos.
  - Un 403 de la API se muestra igual como mensaje de permiso.
- Fechas y horas se muestran en la zona horaria del consultorio (RN-EX-02). El alta de un bloqueo envía la hora local sin desplazamiento, como espera la API.
- Cada pestaña tiene estados de carga, vacío, error al cargar con "Reintentar", guardando y guardado.

Fuera de alcance:

- Cambios en el backend o en la API de C-08.
- Edición de un bloqueo existente: la API no la tiene, así que se elimina y se vuelve a crear.
- Cambio de zona horaria del consultorio y gestión de usuarios o de la recepción (US-005).
- La página pública `/c/<slug>` (C-16): esta pantalla solo muestra y copia su link.

## Capabilities

### New Capabilities
- `clinic-settings-pages`: pantallas del panel para ver y editar los datos y el link público del consultorio, horarios, prestaciones, bloqueos y reglas de reserva y recordatorio, con permisos por rol.

### Modified Capabilities
<!-- Ninguna: la sección se cuelga del shell con el mecanismo previsto en panel-shell (design D4 de C-07); el requisito "Secciones aún no disponibles" sigue valiendo para las demás. -->

## Impact

- **Código**:
  - `frontend/src/pages/panel/configuracion/` (nuevo), con sus tests.
  - `frontend/src/pages/panel/shell.ts`: `render` de la entrada `configuracion` de `SECCIONES`.
  - `frontend/src/styles/components.css`: solo los componentes nuevos que salgan del mockup (pestañas, tabla, filas de franjas), usando tokens.
- **API**: consume endpoints existentes de C-08:
  - `GET/PUT /api/consultorio` y `GET/PUT /api/consultorio/horarios`.
  - `GET/POST/PUT/DELETE /api/prestaciones` y `GET/POST/DELETE /api/bloqueos`.
- **Dependencias**: ninguna nueva.
- **Gate**: requiere mockups aprobados (`mockups/`) antes de implementar (design system revisión 1, `system-and-mockups`).
- **Roadmap**: destraba C-13, junto con C-12, que ya está fusionada. La ficha pasa de m3 a m1.
