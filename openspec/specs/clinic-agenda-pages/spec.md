# clinic-agenda-pages Specification

## Purpose

Define las pantallas del panel con las que el consultorio ve su agenda por día y por semana, carga, cancela y reprograma turnos, registra la asistencia, y busca, da de alta y edita pacientes.

## Requirements

### Requirement: Agenda por día y por semana
La sección `/panel/agenda` SHALL mostrar la vista Día por defecto, con el día de hoy en la zona del consultorio, y SHALL permitir pasar a la vista Semana (lunes a domingo), ir a hoy y avanzar o retroceder un día o una semana. La vista y la fecha SHALL reflejarse en la URL (`?vista=dia|semana&fecha=AAAA-MM-DD`) y abrir esa URL SHALL mostrar esa vista.

#### Scenario: Semana pedida por URL
- **WHEN** se abre `/panel/agenda?vista=semana&fecha=2030-01-10`
- **THEN** se pide `GET /api/agenda?desde=2030-01-07&hasta=2030-01-13` y se muestran siete columnas

#### Scenario: Del día de la semana a su vista diaria
- **WHEN** en la vista Semana se elige la cabecera del martes 8
- **THEN** la URL pasa a `?vista=dia&fecha=2030-01-08` y se muestra ese día

### Requirement: Contenido de la agenda
Cada turno SHALL mostrar paciente, prestación, hora y estado. Los sobreturnos, los turnos pendientes de registrar, los bloqueos y los horarios fuera de atención SHALL distinguirse visualmente, y la pantalla SHALL avisar cuántos turnos del rango están pendientes de registrar (RN-AS-01).

#### Scenario: Día con sobreturno y bloqueo
- **GIVEN** un turno confirmado a las 10:00, un sobreturno a la misma hora y un bloqueo de 13:00 a 14:00
- **WHEN** se abre ese día
- **THEN** el sobreturno se marca como tal, el turno común no queda tapado y el bloqueo se muestra con su horario y motivo

#### Scenario: Pendientes de registrar
- **WHEN** el día tiene un turno con `pendienteRegistrar` verdadero
- **THEN** se muestra "1 turno pendiente de registrar" y el turno dice "Pendiente de registrar"

### Requirement: Carga manual de turno
"Nuevo turno" SHALL permitir buscar al paciente por DNI o apellido (2 caracteres o más) o darlo de alta, y elegir una prestación activa, fecha y hora local del consultorio. Sin paciente MUST NOT enviar. Si la API responde 409 de horario ocupado, SHALL ofrecer cargar la misma carga como sobreturno.

#### Scenario: Horario ocupado
- **WHEN** `POST /api/turnos` responde 409 con `type` `/problems/horario-ocupado` y se elige "Cargar como sobreturno"
- **THEN** se reenvía la misma carga con `esSobreturno: true` y la agenda muestra "Sobreturno cargado"

### Requirement: Cancelar y reprogramar
Un turno `RESERVADO` o `CONFIRMADO` que no empezó SHALL poder cancelarse, con confirmación, y reprogramarse a una fecha y hora local. Un 409 de horario ocupado en la reprogramación MUST NOT ofrecer sobreturno. Tras el éxito la agenda SHALL recargarse y avisar que se envió el email.

#### Scenario: Cancelación confirmada
- **WHEN** se elige "Cancelar turno" y se confirma
- **THEN** se envía `POST /api/turnos/{id}/cancelar`, se muestra "Turno cancelado" y se vuelve a pedir la agenda

### Requirement: Registro de asistencia
Desde el inicio del turno SHALL ofrecerse Atendido y Ausente; sobre un turno ya marcado SHALL ofrecerse corregirlo. Antes del inicio MUST NOT ofrecerse.

#### Scenario: Ausente
- **WHEN** en un turno pendiente se elige "Ausente"
- **THEN** se envía `PATCH /api/turnos/{id}/estado` con `{ "estado": "AUSENTE" }` y se muestra "Asistencia registrada"

### Requirement: Pacientes
La sección `/panel/pacientes` SHALL buscar por DNI o apellido (2 caracteres o más), dar de alta pacientes y mostrar la ficha con contacto, contador de ausencias (RN-AS-03) y turnos. La edición de contacto MUST NOT permitir cambiar el DNI. Un DNI repetido (409) SHALL marcarse en el campo.

#### Scenario: Ficha
- **WHEN** se abre `/panel/pacientes?id=pa1`
- **THEN** se pide `GET /api/pacientes/pa1` y se muestran las ausencias y los turnos con su estado
