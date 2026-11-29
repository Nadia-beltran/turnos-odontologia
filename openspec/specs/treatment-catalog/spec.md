# treatment-catalog Specification

## Purpose
Mantiene el catálogo de prestaciones de cada consultorio, con la duración que tomará cada turno y si se puede reservar online.

## Requirements

### Requirement: Listado de prestaciones
`GET /api/prestaciones` SHALL devolver todas las prestaciones del consultorio de la sesión, activas e inactivas, con nombre, duración en minutos, `reservable_online` y `activa`, ordenadas por nombre. Pueden leerlo `ODONTOLOGO` y `RECEPCION`.

#### Scenario: Prestaciones sugeridas
- **GIVEN** (DADO) un consultorio recién registrado
- **WHEN** (CUANDO) el odontólogo pide `GET /api/prestaciones`
- **THEN** (ENTONCES) la respuesta es 200 con Consulta (30), Limpieza (45), Arreglo/obturación (45), Extracción (60) y Control (20), todas activas y reservables online

### Requirement: Alta y edición de prestaciones
`POST /api/prestaciones` SHALL crear una prestación activa (201) y `PUT /api/prestaciones/{id}` SHALL reemplazar nombre, duración, `reservable_online` y `activa`. Solo el `ODONTOLOGO` puede hacerlo. Cada alta o edición SHALL quedar en `auditoria`, la edición con el estado previo.

#### Scenario: Alta válida
- **WHEN** (CUANDO) el odontólogo crea la prestación `Blanqueamiento` de 90 min no reservable online
- **THEN** (ENTONCES) la respuesta es 201 con la prestación activa y existe un registro de auditoría del alta

#### Scenario: Edición reactiva una prestación
- **GIVEN** (DADO) una prestación inactiva
- **WHEN** (CUANDO) el odontólogo la edita con `activa` verdadero
- **THEN** (ENTONCES) la respuesta es 200 y la prestación vuelve a estar activa

#### Scenario: Recepción no puede crear
- **WHEN** (CUANDO) una recepcionista envía un `POST /api/prestaciones`
- **THEN** (ENTONCES) la respuesta es 403

### Requirement: Duración y nombre válidos
La duración MUST ir de 5 a 480 minutos en múltiplos de 5 y el nombre MUST tener de 1 a 80 caracteres. El nombre SHALL ser único dentro del consultorio: un nombre repetido responde 409. Un valor inválido responde 400. La base MUST rechazar también una duración inválida.

#### Scenario: Duración no múltiplo de 5
- **WHEN** (CUANDO) el odontólogo crea una prestación de 32 min
- **THEN** (ENTONCES) la respuesta es 400 con error en la duración

#### Scenario: Duración en los límites
- **WHEN** (CUANDO) el odontólogo crea prestaciones de 5 y de 480 min
- **THEN** (ENTONCES) ambas respuestas son 201

#### Scenario: Duración fuera de rango
- **WHEN** (CUANDO) el odontólogo crea una prestación de 485 min
- **THEN** (ENTONCES) la respuesta es 400

#### Scenario: Nombre repetido
- **WHEN** (CUANDO) el odontólogo crea otra prestación llamada `Consulta`
- **THEN** (ENTONCES) la respuesta es 409 en formato Problem Details

### Requirement: Baja lógica de prestaciones
`DELETE /api/prestaciones/{id}` SHALL marcar la prestación como inactiva (204) en lugar de borrarla, para no afectar turnos ya reservados (US-012). La baja SHALL quedar en `auditoria`. Solo el `ODONTOLOGO` puede hacerlo.

#### Scenario: Desactivar
- **WHEN** (CUANDO) el odontólogo pide `DELETE` de la prestación `Control`
- **THEN** (ENTONCES) la respuesta es 204 y `GET /api/prestaciones` la sigue listando con `activa` falso

### Requirement: Prestaciones aisladas por consultorio
Una prestación de otro consultorio MUST comportarse como inexistente: leerla, editarla o desactivarla por su id SHALL responder 404 sin modificarla.

#### Scenario: Editar una prestación ajena
- **GIVEN** (DADO) una prestación del consultorio B
- **WHEN** (CUANDO) el odontólogo de A envía `PUT /api/prestaciones/{id}` con ese id
- **THEN** (ENTONCES) la respuesta es 404 y la prestación de B no cambia

#### Scenario: Mismo nombre en otro consultorio
- **GIVEN** (DADO) el consultorio B tiene la prestación `Blanqueamiento`
- **WHEN** (CUANDO) el odontólogo de A crea `Blanqueamiento`
- **THEN** (ENTONCES) la respuesta es 201
