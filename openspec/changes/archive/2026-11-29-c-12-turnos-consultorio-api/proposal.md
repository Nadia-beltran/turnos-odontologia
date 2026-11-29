# Proposal

## Why

C-10 dejó el turno y el paciente modelados (estados, exclusión, auditoría, aviso `TurnoLiberado`) y C-11 calcula la disponibilidad, pero el consultorio todavía no tiene ninguna API para operar su agenda. Sin C-12 no se puede cargar, mover ni cancelar un turno, registrar asistencia (base de la métrica de ausentismo) ni buscar pacientes, y el paciente no recibe ningún email. Es el siguiente paso del camino crítico y desbloquea C-13, C-14 y C-15.

## What Changes

- `GET /api/agenda?desde=&hasta=`: turnos activos del rango (fechas locales del consultorio) con paciente, prestación, estado, sobreturno y la marca "pendiente de registrar" (RN-AS-01).
- `POST /api/turnos`: carga manual con origen `CONSULTORIO`, también fuera del horario de atención (RN-AG-07) y solo con inicio futuro. Si el horario está ocupado responde 409 indicando que se puede reintentar como sobreturno (RN-AG-02).
- `POST /api/turnos/{id}/cancelar` y `POST /api/turnos/{id}/reprogramar`: solo antes del inicio del turno (RN-TU-04); la reprogramación es atómica y solo a un horario futuro (RN-TU-05, RN-TU-07).
- `PATCH /api/turnos/{id}/estado`: `ATENDIDO` o `AUSENTE` desde el inicio; sobre un turno ya marcado, es la corrección auditada.
- `GET /api/pacientes?q=` (DNI o apellido), `POST /api/pacientes`, `GET /api/pacientes/{id}` (con sus turnos y contador de ausencias, RN-AS-03) y `PUT /api/pacientes/{id}`. El alta se suma al scope de la ficha porque US-021 pide crear al paciente al cargar el turno.
- Emails `RESERVA_CONFIRMADA`, `TURNO_CANCELADO` y `TURNO_REPROGRAMADO` encolados en el outbox desde `TurnoService`, en la misma transacción, con sus plantillas HTML y texto. El alta de turno emite el token de gestión que va en el link `/t/{token}`. Al vivir en `TurnoService`, C-14, C-15 y C-17 los heredan sin código propio.
- Errores del dominio de turnos y pacientes traducidos a Problem Details (404, 409, 400).

Fuera de scope: reglas del paciente online (24 h, límite por DNI, apellido: C-14 y C-15), lista de espera (C-17), recordatorios (C-15), pantallas (C-13). Sin migraciones: los tipos de notificación ya están en `notificacion_tipo_check`.

## Capabilities

### New Capabilities
- `clinic-agenda`: API del consultorio para ver la agenda y cargar, cancelar, reprogramar y registrar la asistencia de turnos.

### Modified Capabilities
- `appointment-lifecycle`: el alta emite token de gestión y cada alta, cancelación y reprogramación encola el email al paciente.
- `patient-registry`: búsqueda por DNI o apellido, contador de ausencias y endpoints HTTP del consultorio para pacientes.

## Impact

- Código: `backend/src/main/java/ar/turnos/turnos/` (controllers, DTOs, handler, cambios en `TurnoService` y `TurnoRepository`), `backend/src/main/java/ar/turnos/pacientes/` (controller, DTOs, búsqueda en `PacienteRepository`), plantillas en `backend/src/main/resources/templates/email/`.
- API pública nueva bajo `/api/agenda`, `/api/turnos`, `/api/pacientes`, solo para `ODONTOLOGO` y `RECEPCION`.
- Tests de C-10 que crean turnos pasan a encolar un email y un token: hay que ajustar los que cuentan filas.
- Sin dependencias nuevas ni migraciones.
