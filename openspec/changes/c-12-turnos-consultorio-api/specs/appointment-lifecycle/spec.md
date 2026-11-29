## ADDED Requirements

### Requirement: Token de gestión al crear un turno
Cada turno creado por un alta (carga manual, reserva online u oferta de lista de espera) SHALL tener un token de gestión vigente emitido en la misma transacción, que va en el email de confirmación. Como en la reprogramación (RN-TU-07), solo se guarda su hash (RN-SG-01).

#### Scenario: Alta con token
- **WHEN** (CUANDO) se crea un turno
- **THEN** (ENTONCES) existe un token de gestión vigente para ese turno y en la base solo está su hash

### Requirement: Emails al paciente por cambios del turno
En la misma transacción del cambio, el sistema SHALL encolar en el outbox un email al email del paciente (RN-NO-01): `RESERVA_CONFIRMADA` al crear un turno, con prestación, fecha y hora en la zona del consultorio, dirección del consultorio y el link `/t/{token}`; `TURNO_CANCELADO` al cancelarlo, quien sea el actor, con el turno cancelado y el link para volver a reservar `/c/{slug}`; y `TURNO_REPROGRAMADO` al reprogramarlo, con los datos del turno nuevo y su link `/t/{token}` nuevo. Si la transacción se revierte, MUST NOT quedar ningún email encolado. El payload MUST NOT incluir DNI ni datos clínicos (RN-SG-06). Confirmar y registrar asistencia MUST NOT encolar emails.

#### Scenario: Carga manual encola confirmación
- **GIVEN** (DADO) un paciente ficticio con email `paciente.ficticio@example.com`
- **WHEN** (CUANDO) se le carga un turno de `Consulta` mañana a las 10:00 local
- **THEN** (ENTONCES) hay una notificación `RESERVA_CONFIRMADA` pendiente para ese email, con la hora `10:00` local y un link `/t/` que resuelve a ese turno

#### Scenario: Cancelación encola aviso
- **WHEN** (CUANDO) se cancela un turno
- **THEN** (ENTONCES) hay una notificación `TURNO_CANCELADO` pendiente para el email del paciente

#### Scenario: Reprogramación encola el link nuevo
- **WHEN** (CUANDO) se reprograma un turno
- **THEN** (ENTONCES) hay una notificación `TURNO_REPROGRAMADO` con el horario nuevo y un link `/t/` que resuelve al turno nuevo, y el token del original ya no resuelve

#### Scenario: Alta rechazada sin email
- **WHEN** (CUANDO) un alta falla como horario ocupado
- **THEN** (ENTONCES) no queda ninguna notificación encolada de esa alta

#### Scenario: Asistencia sin email
- **WHEN** (CUANDO) se registra `ATENDIDO` en un turno
- **THEN** (ENTONCES) no se encola ninguna notificación
