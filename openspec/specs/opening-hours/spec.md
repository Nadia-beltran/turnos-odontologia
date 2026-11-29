# opening-hours Specification

## Purpose
Define las franjas semanales en las que atiende el consultorio, base del cálculo de disponibilidad para la reserva online (RN-AG-04).

## Requirements

### Requirement: Consulta del horario semanal
`GET /api/consultorio/horarios` SHALL devolver las franjas del consultorio de la sesión (día ISO 1 a 7, hora de inicio y de fin en la hora local del consultorio), ordenadas por día y hora de inicio. Pueden leerlo `ODONTOLOGO` y `RECEPCION`.

#### Scenario: Horario por defecto
- **GIVEN** (DADO) un consultorio recién registrado
- **WHEN** (CUANDO) el odontólogo pide `GET /api/consultorio/horarios`
- **THEN** (ENTONCES) la respuesta es 200 con cinco franjas, de lunes (1) a viernes (5), de 09:00 a 18:00

### Requirement: Reemplazo del horario semanal
`PUT /api/consultorio/horarios` SHALL reemplazar de forma atómica todas las franjas del consultorio por las enviadas. Se admiten varias franjas por día y una lista vacía. Solo el `ODONTOLOGO` puede hacerlo. El reemplazo SHALL quedar en `auditoria` con las franjas anteriores y no modifica turnos existentes (US-011).

#### Scenario: Dos franjas el mismo día
- **WHEN** (CUANDO) el odontólogo envía para el lunes las franjas 09:00–13:00 y 15:00–19:00
- **THEN** (ENTONCES) la respuesta es 200, el lunes tiene exactamente esas dos franjas y hay un registro de auditoría con el horario anterior

#### Scenario: Recepción no puede reemplazar
- **WHEN** (CUANDO) una recepcionista envía un `PUT /api/consultorio/horarios`
- **THEN** (ENTONCES) la respuesta es 403 y el horario no cambia

### Requirement: Franjas válidas y sin superposición
Cada franja MUST tener día entre 1 y 7 y hora de fin posterior a la de inicio. Las franjas de un mismo día MUST NOT superponerse; dos franjas contiguas (una termina cuando empieza la otra) no se superponen. Una semana inválida SHALL responder 400 y no cambiar nada.

#### Scenario: Franjas superpuestas
- **WHEN** (CUANDO) el odontólogo envía para el martes 09:00–13:00 y 12:00–16:00
- **THEN** (ENTONCES) la respuesta es 400 en formato Problem Details y el horario anterior sigue igual

#### Scenario: Franjas contiguas
- **WHEN** (CUANDO) el odontólogo envía para el martes 09:00–13:00 y 13:00–17:00
- **THEN** (ENTONCES) la respuesta es 200

#### Scenario: Fin antes del inicio
- **WHEN** (CUANDO) el odontólogo envía una franja 18:00–09:00
- **THEN** (ENTONCES) la respuesta es 400

#### Scenario: Día fuera de rango
- **WHEN** (CUANDO) el odontólogo envía una franja con día 8
- **THEN** (ENTONCES) la respuesta es 400

### Requirement: Horarios aislados por consultorio
Las franjas SHALL leerse y reemplazarse solo dentro del consultorio de la sesión; el reemplazo de un consultorio MUST NOT tocar las franjas de otro.

#### Scenario: Reemplazo no afecta a otro consultorio
- **GIVEN** (DADO) dos consultorios A y B con su horario por defecto
- **WHEN** (CUANDO) el odontólogo de A reemplaza su horario por una lista vacía
- **THEN** (ENTONCES) B conserva sus cinco franjas
