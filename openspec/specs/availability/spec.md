# availability Specification

## Purpose

Calcula qué inicios de turno están libres para una prestación en un consultorio: dentro de las franjas de atención, sin bloqueos ni turnos activos superpuestos, respetando la anticipación mínima y el horizonte de reserva, en pasos de 15 minutos y en la zona horaria del consultorio. La usan la reserva online y la agenda del consultorio.

## Requirements

### Requirement: Horarios disponibles según RN-AG-04
El sistema SHALL devolver como disponible un inicio de turno solo si el turno completo (duración de la prestación) cae dentro de una franja de atención, no se superpone con ningún bloqueo ni con ningún turno activo, empieza al menos `anticipacion_minima_reserva_min` minutos después del momento actual y está dentro de `horizonte_reserva_dias`.

#### Scenario: Día con una franja libre
- **WHEN** hay una franja 09:00–12:00, una prestación de 30 min y ningún bloqueo ni turno
- **THEN** se ofrecen los inicios 09:00, 09:15, … hasta 11:30 inclusive

#### Scenario: El turno no entra antes del fin de la franja
- **WHEN** la franja termina a las 12:00 y la prestación dura 30 min
- **THEN** 11:45 no se ofrece y 11:30 sí

#### Scenario: Franjas partidas
- **WHEN** hay franjas 09:00–12:00 y 15:00–18:00
- **THEN** no se ofrece ningún inicio entre 12:00 y 15:00 y un turno nunca cruza el corte entre franjas

#### Scenario: Bloqueo parcial
- **WHEN** un bloqueo cubre 10:00–11:00 dentro de una franja
- **THEN** no se ofrece ningún inicio cuyo turno se superponga con el bloqueo; un turno que termina justo a las 10:00 o empieza justo a las 11:00 sí se ofrece

#### Scenario: Turno activo ocupa el horario
- **WHEN** existe un turno activo de 09:30 a 10:00
- **THEN** no se ofrecen inicios que se superpongan con él

#### Scenario: Turno cancelado libera el horario
- **WHEN** un turno pasa a `CANCELADO` o `REPROGRAMADO`
- **THEN** su horario vuelve a ofrecerse

#### Scenario: Sobreturno ocupa el horario
- **WHEN** existe un sobreturno activo en un horario
- **THEN** ese horario no se ofrece online

#### Scenario: Anticipación mínima
- **WHEN** son las 09:00 y la anticipación mínima es 60 min
- **THEN** no se ofrece ningún inicio anterior a las 10:00 del mismo día; las 10:00 sí

#### Scenario: Horizonte de reserva
- **WHEN** el horizonte es de 60 días
- **THEN** no se ofrece ningún inicio posterior a ahora + 60 días

### Requirement: Inicios en pasos de 15 minutos
El sistema SHALL generar los inicios en pasos de 15 minutos contados desde el inicio de cada franja (RN-AG-05).

#### Scenario: Franja que no empieza en hora redonda
- **WHEN** la franja empieza a las 09:10
- **THEN** los inicios son 09:10, 09:25, 09:40, …

### Requirement: Zona horaria del consultorio
El sistema SHALL interpretar franjas y fechas en la zona horaria del consultorio y devolver los inicios como instantes UTC (RN-EX-02). El rango `desde`/`hasta` SHALL incluir ambas fechas completas.

#### Scenario: Conversión a UTC
- **WHEN** el consultorio está en `America/Argentina/Buenos_Aires` (UTC-3) y la franja empieza a las 09:00
- **THEN** el primer inicio es las 12:00 UTC

#### Scenario: Cambio de día en UTC
- **WHEN** una franja local 22:00–23:30 en UTC-3 produce inicios a las 01:00 UTC del día siguiente
- **THEN** pertenecen al día local de la franja y se ofrecen en la fecha local correcta

#### Scenario: Cambio de horario de verano
- **WHEN** la zona del consultorio tiene un día con 23 o 25 horas
- **THEN** los inicios se calculan sobre la hora local real, sin duplicar ni omitir horarios válidos

### Requirement: Aislamiento por consultorio
El sistema SHALL calcular la disponibilidad usando solo franjas, bloqueos y turnos del consultorio indicado (RN-MT-01).

#### Scenario: Otro consultorio con turnos
- **WHEN** otro consultorio tiene turnos en el mismo horario
- **THEN** no afectan la disponibilidad del primero
