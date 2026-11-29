# schedule-blocks Specification

## Purpose
Permite bloquear días u horas (feriados, vacaciones u otros motivos) para que no se ofrezcan turnos, avisando qué turnos activos quedan afectados sin cancelarlos.

## Requirements

### Requirement: Listado de bloqueos
`GET /api/bloqueos` SHALL devolver los bloqueos del consultorio de la sesión con id, inicio, fin, tipo y motivo, ordenados por inicio. Los instantes se devuelven en ISO-8601 con el desplazamiento de la zona horaria del consultorio (RN-EX-02). Pueden usarlo `ODONTOLOGO` y `RECEPCION`.

#### Scenario: Listado ordenado
- **GIVEN** (DADO) dos bloqueos cargados en orden inverso
- **WHEN** (CUANDO) la recepcionista pide `GET /api/bloqueos`
- **THEN** (ENTONCES) la respuesta es 200 con ambos ordenados por inicio y con desplazamiento `-03:00`

### Requirement: Alta de bloqueo
`POST /api/bloqueos` SHALL crear un bloqueo (201) con inicio y fin en la hora local del consultorio, tipo `FERIADO`, `VACACIONES` u `OTRO` y motivo opcional de hasta 120 caracteres; se guarda en UTC y con el usuario que lo creó. El fin MUST ser posterior al inicio (si no, 400). El alta SHALL quedar en `auditoria`.

#### Scenario: Feriado de un día
- **WHEN** (CUANDO) el odontólogo crea un bloqueo `FERIADO` del 2026-12-25T00:00 al 2026-12-26T00:00
- **THEN** (ENTONCES) la respuesta es 201, en la base el inicio es `2026-12-25T03:00Z` y existe un registro de auditoría del alta

#### Scenario: Fin igual al inicio
- **WHEN** (CUANDO) se crea un bloqueo con fin igual al inicio
- **THEN** (ENTONCES) la respuesta es 400 y no se crea nada

#### Scenario: Tipo desconocido
- **WHEN** (CUANDO) se crea un bloqueo con tipo `LICENCIA`
- **THEN** (ENTONCES) la respuesta es 400

### Requirement: Turnos afectados sin cancelación
La respuesta del alta SHALL incluir la lista `turnosAfectados` con los turnos activos del consultorio que se superponen con el bloqueo, y MUST NOT cancelarlos ni modificarlos (RN-AG-06). Mientras no existan turnos en el sistema, la lista SHALL estar vacía.

#### Scenario: Sin turnos en el sistema
- **WHEN** (CUANDO) el odontólogo crea un bloqueo
- **THEN** (ENTONCES) la respuesta incluye `turnosAfectados` como lista vacía

### Requirement: Eliminación de bloqueo
`DELETE /api/bloqueos/{id}` SHALL borrar el bloqueo (204) y registrar en `auditoria` sus datos previos. Un bloqueo inexistente o de otro consultorio SHALL responder 404 sin borrar nada.

#### Scenario: Eliminar un bloqueo propio
- **WHEN** (CUANDO) la recepcionista elimina un bloqueo de su consultorio
- **THEN** (ENTONCES) la respuesta es 204, el bloqueo ya no se lista y existe un registro de auditoría con sus datos

#### Scenario: Eliminar un bloqueo ajeno
- **GIVEN** (DADO) un bloqueo del consultorio B
- **WHEN** (CUANDO) el odontólogo de A pide `DELETE` con ese id
- **THEN** (ENTONCES) la respuesta es 404 y el bloqueo de B sigue existiendo

### Requirement: Bloqueos aislados por consultorio
`GET /api/bloqueos` MUST NOT devolver bloqueos de otro consultorio.

#### Scenario: Listado propio
- **GIVEN** (DADO) un bloqueo en A y otro en B
- **WHEN** (CUANDO) el odontólogo de A pide `GET /api/bloqueos`
- **THEN** (ENTONCES) solo ve el bloqueo de A
