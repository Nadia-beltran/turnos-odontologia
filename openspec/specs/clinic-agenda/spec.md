# clinic-agenda Specification

## Purpose

Da al consultorio (odontólogo y recepción) la API para operar su agenda: ver los turnos de un rango, cargar turnos manuales con opción de sobreturno, cancelarlos y reprogramarlos antes de su inicio, y registrar o corregir la asistencia que alimenta la medición del ausentismo.

## Requirements

### Requirement: Acceso solo del consultorio
Los endpoints `/api/agenda` y `/api/turnos` SHALL estar disponibles solo para `ODONTOLOGO` y `RECEPCION` con sesión, y operar siempre sobre el consultorio de la sesión (RN-MT-02). Sin sesión MUST responder 401 y con otro rol 403. Un turno de otro consultorio MUST responder 404 sin modificarse.

#### Scenario: Sin sesión
- **WHEN** (CUANDO) se pide `GET /api/agenda` sin sesión
- **THEN** (ENTONCES) la respuesta es 401

#### Scenario: Turno de otro consultorio
- **GIVEN** (DADO) un turno ficticio del consultorio B
- **WHEN** (CUANDO) la recepcionista de A pide `POST /api/turnos/{id}/cancelar` con su id
- **THEN** (ENTONCES) la respuesta es 404 y el turno de B no cambia

### Requirement: Agenda por rango de fechas
`GET /api/agenda?desde=&hasta=` SHALL devolver los turnos activos (`RESERVADO`, `CONFIRMADO`, `ATENDIDO`, `AUSENTE`), sobreturnos incluidos, cuyo inicio cae entre `desde` y `hasta` (fechas locales del consultorio, ambas inclusivas), ordenados por inicio.

#### Scenario: Día con turnos
- **GIVEN** (DADO) en A un turno `CONFIRMADO` de `Paciente Ficticio` para `Consulta` el 2026-12-01 a las 10:00 local y un sobreturno a la misma hora
- **WHEN** (CUANDO) se pide `GET /api/agenda?desde=2026-12-01&hasta=2026-12-01`
- **THEN** (ENTONCES) la respuesta es 200 con los dos turnos, el inicio `2026-12-01T10:00:00-03:00`, uno marcado como sobreturno, y sin DNI ni contacto

#### Scenario: Cancelados fuera de la agenda
- **GIVEN** (DADO) un turno `CANCELADO` y uno `REPROGRAMADO` en el día
- **WHEN** (CUANDO) se pide la agenda del día
- **THEN** (ENTONCES) ninguno de los dos aparece

### Requirement: Campos de cada turno de la agenda
Cada turno de `GET /api/agenda` SHALL incluir id, inicio y fin en ISO-8601 con el desplazamiento del consultorio, estado, si es sobreturno, origen, id y nombre y apellido del paciente, id y nombre de la prestación, y `pendienteRegistrar`, verdadero cuando el turno está `RESERVADO` o `CONFIRMADO` y su inicio ya pasó (RN-AS-01).

#### Scenario: Turno pasado sin registrar
- **GIVEN** (DADO) un turno `RESERVADO` que empezó hace una hora y otro `ATENDIDO` de la misma mañana
- **WHEN** (CUANDO) se pide la agenda del día
- **THEN** (ENTONCES) el primero tiene `pendienteRegistrar` verdadero y el segundo falso

### Requirement: Datos y rango válidos de la agenda
La respuesta de `GET /api/agenda` MUST NOT incluir DNI, email, teléfono ni datos clínicos. Un rango con `hasta` anterior a `desde`, de más de 31 días o con fechas inválidas MUST responder 400.

#### Scenario: Rango demasiado largo
- **WHEN** (CUANDO) se pide `GET /api/agenda?desde=2026-12-01&hasta=2027-01-15`
- **THEN** (ENTONCES) la respuesta es 400

### Requirement: Carga manual de turno
`POST /api/turnos` con paciente, prestación, inicio en la hora local del consultorio y `esSobreturno` SHALL crear un turno `RESERVADO` con origen `CONSULTORIO` (201) y devolverlo en el formato de la agenda. El consultorio SHALL poder cargarlo fuera del horario de atención y sobre bloqueos (RN-AG-07).

#### Scenario: Turno fuera de horario
- **GIVEN** (DADO) el consultorio A atiende hasta las 18:00 local
- **WHEN** (CUANDO) la recepcionista carga un turno a las 19:00 local de mañana
- **THEN** (ENTONCES) la respuesta es 201 y el turno queda `RESERVADO` con origen `CONSULTORIO`

### Requirement: Errores de la carga manual
En `POST /api/turnos`, un inicio que no sea posterior al instante actual MUST responder 400. Un paciente o una prestación inexistentes o de otro consultorio MUST responder 404. Ninguna respuesta de error deja turno creado.

#### Scenario: Inicio en el pasado
- **WHEN** (CUANDO) se carga un turno con inicio hace una hora
- **THEN** (ENTONCES) la respuesta es 400 y no se crea ningún turno

### Requirement: Horario ocupado ofrece sobreturno
Si la carga manual sin sobreturno choca con otro turno activo, la respuesta SHALL ser 409 con un Problem Details que lo identifica como horario ocupado y con `sobreturnoPosible` verdadero, sin crear nada (RN-AG-01, RN-AG-02). Reenviar la misma carga con `esSobreturno` verdadero SHALL crearla marcada como sobreturno.

#### Scenario: Choque y reintento como sobreturno
- **GIVEN** (DADO) un turno `CONFIRMADO` mañana de 10:00 a 10:30 local
- **WHEN** (CUANDO) se carga otro turno común a las 10:00 y después el mismo con `esSobreturno` verdadero
- **THEN** (ENTONCES) la primera respuesta es 409 con `sobreturnoPosible` verdadero y la segunda es 201 con el turno marcado como sobreturno

### Requirement: Cancelación desde el consultorio
`POST /api/turnos/{id}/cancelar` SHALL pasar un turno `RESERVADO` o `CONFIRMADO` a `CANCELADO` con `cancelado_por` `CONSULTORIO` (200) solo antes de su inicio (RN-TU-04), y avisar el horario liberado (RN-TU-06). Desde el inicio, o sobre un turno en otro estado, MUST responder 409 sin cambios.

#### Scenario: Cancelación válida
- **GIVEN** (DADO) un turno `CONFIRMADO` de mañana
- **WHEN** (CUANDO) el odontólogo lo cancela
- **THEN** (ENTONCES) la respuesta es 200, el turno queda `CANCELADO` por `CONSULTORIO` y se emite el aviso de turno liberado

#### Scenario: Turno ya empezado
- **GIVEN** (DADO) un turno `RESERVADO` que empezó hace 5 minutos
- **WHEN** (CUANDO) se intenta cancelar
- **THEN** (ENTONCES) la respuesta es 409 y el turno sigue `RESERVADO`

### Requirement: Reprogramación desde el consultorio
`POST /api/turnos/{id}/reprogramar` con un inicio nuevo en la hora local del consultorio SHALL reprogramar atómicamente un turno `RESERVADO` o `CONFIRMADO` antes de su inicio (RN-TU-04, RN-TU-05) y devolver el turno nuevo (200). El turno nuevo no es sobreturno y puede quedar fuera del horario de atención (RN-AG-07).

#### Scenario: Reprogramación válida
- **GIVEN** (DADO) un turno `CONFIRMADO` mañana a las 10:00 local
- **WHEN** (CUANDO) se reprograma a pasado mañana a las 15:00 local
- **THEN** (ENTONCES) la respuesta es 200 con un turno `RESERVADO` a las 15:00, y el original queda `REPROGRAMADO`

### Requirement: Errores de la reprogramación
En `POST /api/turnos/{id}/reprogramar`, un inicio nuevo que no sea futuro MUST responder 400; un horario ocupado, 409 de horario ocupado sin `sobreturnoPosible`; un turno ya empezado o en otro estado, 409. En todos los errores el turno original queda intacto.

#### Scenario: Horario nuevo ocupado
- **GIVEN** (DADO) otro turno activo pasado mañana a las 15:00 local
- **WHEN** (CUANDO) se reprograma a ese horario
- **THEN** (ENTONCES) la respuesta es 409, el original sigue `CONFIRMADO` y no se crea ningún turno

### Requirement: Registro y corrección de asistencia
`PATCH /api/turnos/{id}/estado` con `ATENDIDO` o `AUSENTE` SHALL registrar la asistencia de un turno `RESERVADO` o `CONFIRMADO` desde su inicio, y sobre un turno `ATENDIDO` o `AUSENTE` SHALL corregirla, en ambos casos auditado con el estado previo (RN-AS-01, RN-TU-01). Pedir el mismo estado que ya tiene MUST responder 200 sin cambios ni auditoría. Antes del inicio, o sobre un turno cancelado o reprogramado, MUST responder 409. Otro estado pedido MUST responder 400.

#### Scenario: Ausente después del inicio
- **GIVEN** (DADO) un turno `CONFIRMADO` que empezó hace 20 minutos
- **WHEN** (CUANDO) se envía `PATCH` con `AUSENTE`
- **THEN** (ENTONCES) la respuesta es 200 y el turno queda `AUSENTE`

#### Scenario: Antes del inicio
- **GIVEN** (DADO) un turno `RESERVADO` que empieza en 10 minutos
- **WHEN** (CUANDO) se envía `PATCH` con `ATENDIDO`
- **THEN** (ENTONCES) la respuesta es 409 y el turno sigue `RESERVADO`

#### Scenario: Corrección auditada
- **GIVEN** (DADO) un turno `AUSENTE`
- **WHEN** (CUANDO) se envía `PATCH` con `ATENDIDO`
- **THEN** (ENTONCES) la respuesta es 200, el turno queda `ATENDIDO` y hay una fila de auditoría con el estado previo `AUSENTE`

#### Scenario: Estado no permitido
- **WHEN** (CUANDO) se envía `PATCH` con `CONFIRMADO`
- **THEN** (ENTONCES) la respuesta es 400

### Requirement: Conflictos de concurrencia informados
Si dos operaciones modifican el mismo turno a la vez y una pierde por conflicto de concurrencia, esa operación MUST responder 409 sin cambios propios.

#### Scenario: Cancelación y asistencia a la vez
- **WHEN** (CUANDO) una operación detecta que el turno cambió desde que lo leyó
- **THEN** (ENTONCES) la respuesta es 409
