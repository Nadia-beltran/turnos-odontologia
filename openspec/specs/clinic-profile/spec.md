# clinic-profile Specification

## Purpose
Permite que el consultorio consulte y edite sus datos, su slug público y sus reglas de reserva y recordatorio, siempre limitado a su propio consultorio.

## Requirements

### Requirement: Consulta de los datos del consultorio
`GET /api/consultorio` SHALL devolver, para el consultorio de la sesión, nombre, slug, email de contacto, teléfono, dirección, zona horaria, estado, `anticipacion_minima_reserva_min`, `horizonte_reserva_dias` y `horas_recordatorio`. Pueden leerlo `ODONTOLOGO` y `RECEPCION`; el consultorio nunca se elige por un identificador enviado por el cliente (RN-MT-02).

#### Scenario: Odontólogo consulta su consultorio
- **GIVEN** (DADO) un odontólogo con sesión iniciada en el consultorio `Consultorio Prueba Norte`
- **WHEN** (CUANDO) pide `GET /api/consultorio`
- **THEN** (ENTONCES) la respuesta es 200 con los datos de ese consultorio y las reglas por defecto: 60 min de anticipación, 60 días de horizonte y 48 h de recordatorio

#### Scenario: Recepción también puede leer
- **WHEN** (CUANDO) una recepcionista con sesión pide `GET /api/consultorio`
- **THEN** (ENTONCES) la respuesta es 200 con los datos de su consultorio

#### Scenario: Sin sesión
- **WHEN** (CUANDO) se pide `GET /api/consultorio` sin sesión
- **THEN** (ENTONCES) la respuesta es 401 en formato Problem Details

### Requirement: Edición de los datos y reglas del consultorio
`PUT /api/consultorio` SHALL reemplazar nombre, email de contacto, teléfono, dirección, slug y las tres reglas del consultorio de la sesión, respetando los largos del esquema. Solo el `ODONTOLOGO` puede editar; otro rol MUST recibir 403. La edición SHALL quedar en `auditoria` con el estado previo (RN-SG-02).

#### Scenario: Edición válida
- **WHEN** (CUANDO) el odontólogo envía un `PUT /api/consultorio` válido con el nombre `Consultorio Prueba Sur`
- **THEN** (ENTONCES) la respuesta es 200 con los datos nuevos y existe un registro de auditoría de esa edición con los datos anteriores

#### Scenario: Recepción no puede editar
- **WHEN** (CUANDO) una recepcionista envía un `PUT /api/consultorio`
- **THEN** (ENTONCES) la respuesta es 403 y el consultorio no cambia

#### Scenario: Campos obligatorios ausentes
- **WHEN** (CUANDO) el odontólogo envía un `PUT /api/consultorio` sin nombre
- **THEN** (ENTONCES) la respuesta es 400 con el detalle por campo y el consultorio no cambia

### Requirement: Slug válido y único
El slug MUST tener de 3 a 60 caracteres, solo letras minúsculas, números y guiones, sin guion al principio ni al final (RN-AU-07), y SHALL ser único en todo el sistema. Un slug con formato inválido SHALL responder 400; uno ya usado por otro consultorio SHALL responder 409. Volver a enviar el slug propio no es conflicto.

#### Scenario: Slug con formato inválido
- **WHEN** (CUANDO) el odontólogo envía el slug `Mi Consultorio`
- **THEN** (ENTONCES) la respuesta es 400 con error en el campo `slug`

#### Scenario: Slug de otro consultorio
- **GIVEN** (DADO) otro consultorio con el slug `consultorio-prueba-sur`
- **WHEN** (CUANDO) el odontólogo envía ese slug
- **THEN** (ENTONCES) la respuesta es 409 en formato Problem Details y su slug no cambia

#### Scenario: Mantener el slug propio
- **WHEN** (CUANDO) el odontólogo envía su propio slug sin cambios junto con otro nombre
- **THEN** (ENTONCES) la respuesta es 200

### Requirement: Reglas de reserva y recordatorio acotadas
`anticipacion_minima_reserva_min` MUST estar entre 0 y 10080 (7 días), `horizonte_reserva_dias` entre 1 y 365 y `horas_recordatorio` entre 25 y 168 (RN-NO-02, US-014). Un valor fuera de rango SHALL responder 400 y la base MUST rechazarlo también.

#### Scenario: Recordatorio de 24 h
- **WHEN** (CUANDO) el odontólogo envía `horas_recordatorio` = 24
- **THEN** (ENTONCES) la respuesta es 400 con error en ese campo

#### Scenario: Recordatorio de 25 h
- **WHEN** (CUANDO) el odontólogo envía `horas_recordatorio` = 25
- **THEN** (ENTONCES) la respuesta es 200 y la regla queda en 25

#### Scenario: Horizonte cero
- **WHEN** (CUANDO) el odontólogo envía `horizonte_reserva_dias` = 0
- **THEN** (ENTONCES) la respuesta es 400
