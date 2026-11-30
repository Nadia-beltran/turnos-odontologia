# Proposal

## Why

La API de agenda, turnos y pacientes (C-12) ya está fusionada, pero en el panel las secciones Agenda y Pacientes todavía muestran "Disponible pronto". Sin estas pantallas el consultorio no puede ver su jornada, cargar turnos telefónicos, cancelar, reprogramar ni registrar la asistencia, que es la base de la medición del ausentismo (RN-AS-02).

## What Changes

- **`/panel/agenda`** (US-020 a US-023):
  - Vistas **Día** y **Semana** (lunes a domingo) con "Hoy", anterior y siguiente. La vista y la fecha quedan en la URL (`?vista=dia&fecha=2026-12-02`).
  - Grilla horaria del design system: turnos con paciente, prestación y estado; sobreturnos en la mitad derecha; turnos pendientes de registrar con borde punteado y aviso; bloqueos y feriados rayados; horarios fuera de atención sombreados; leyenda.
  - **Nuevo turno** (modal): búsqueda por DNI o apellido, o alta de paciente; prestación activa, fecha y hora local. Ante el 409 `/problems/horario-ocupado` ofrece "Cargar como sobreturno".
  - **Detalle del turno** (modal): Reprogramar y Cancelar (con confirmación) antes del inicio; Atendido y Ausente desde el inicio, con corrección si ya estaba marcado.
- **`/panel/pacientes`** (US-060): búsqueda por DNI o apellido, alta, ficha con contacto, contador de ausencias y turnos (enlazan al día en la agenda), y edición de contacto sin cambiar el DNI.
- Mismo comportamiento para `ODONTOLOGO` y `RECEPCION` (matriz RBAC: los dos operan la agenda y los pacientes).

Fuera de alcance:

- Cambios en el backend o en la API de C-12.
- Lista de espera y "liberado · ofrecido" en la agenda (C-17/C-18).
- Ficha clínica (C-20) y reportes (C-22).
- Listado completo de pacientes sin búsqueda: la API solo busca con `q` de 2 caracteres o más.

## Capabilities

### New Capabilities
- `clinic-agenda-pages`: pantallas del panel para ver la agenda por día y por semana, cargar, cancelar y reprogramar turnos, registrar la asistencia, y buscar, dar de alta y editar pacientes.

### Modified Capabilities
<!-- Ninguna: las secciones se cuelgan del shell con `render` (design D4 de C-07). -->

## Impact

- **Código**:
  - `frontend/src/pages/panel/agenda/` y `frontend/src/pages/panel/pacientes/` (nuevos), con sus tests.
  - `frontend/src/pages/panel/shell.ts`: `render` de `agenda` y `pacientes`.
  - `frontend/src/styles/components.css`: bloque C-13 (agenda, eventos, chips de estado, diálogo con formulario, búsqueda).
  - `frontend/src/shared/form.ts`: `campo()` acepta `date`, `time` y `search`.
- **Dependencia**: reutiliza `confirmar` y tipos de `pages/panel/configuracion/` (C-09). C-13 se fusiona después de C-09.
