# appointment-self-service Specification

## Purpose

Permite que un paciente sin cuenta consulte, confirme, cancele o reprograme su turno con el link de gestión del email, respetando el plazo de 24 h y sin exponer datos clínicos (épica 5, Flujo 3).

## Requirements

### Requirement: Consulta del turno por token
`GET /api/public/turnos/{token}`, sin sesión, SHALL devolver para un token vigente: el estado del turno, inicio y fin en la zona horaria del consultorio, el identificador y el nombre de la prestación, los datos de contacto del consultorio (nombre, dirección, teléfono, email, zona horaria y slug), el límite para cancelar y las acciones permitidas. El consultorio se resuelve solo por el token (RN-MT-02).

#### Scenario: Turno con más de 24 h por delante
- **GIVEN** (DADO) un turno ficticio `RESERVADO` de `Consulta` del consultorio A, en `America/Argentina/Buenos_Aires`, que empieza dentro de 3 días a las 10:00 local
- **WHEN** (CUANDO) se pide `GET /api/public/turnos/{token}` con su token vigente
- **THEN** (ENTONCES) la respuesta es 200 con el estado `RESERVADO`, el inicio a las 10:00 con offset `-03:00`, la prestación `Consulta`, el contacto del consultorio A y las acciones confirmar, cancelar y reprogramar habilitadas

#### Scenario: Turno con 24 h o menos por delante
- **GIVEN** (DADO) un turno `CONFIRMADO` que empieza dentro de 23 h
- **WHEN** (CUANDO) se pide su consulta por token
- **THEN** (ENTONCES) la respuesta es 200, solo la acción confirmar está habilitada y cancelar y reprogramar están deshabilitadas

#### Scenario: Turno cancelado
- **GIVEN** (DADO) un turno ya `CANCELADO` cuyo token sigue vigente
- **WHEN** (CUANDO) se pide su consulta por token
- **THEN** (ENTONCES) la respuesta es 200 con el estado `CANCELADO` y ninguna acción habilitada

### Requirement: Respuestas públicas sin datos sensibles
La consulta y las acciones por token MUST NOT devolver DNI, datos clínicos, identificadores internos del paciente ni el token en claro (RN-SG-06, RN-SG-01). Los logs de esas operaciones MUST NOT contener el token en claro ni datos del paciente.

#### Scenario: Paciente con ficha clínica
- **GIVEN** (DADO) un paciente ficticio con DNI `30111222` y evoluciones clínicas cargadas, con un turno vigente
- **WHEN** (CUANDO) se consulta ese turno por token y luego se lo confirma
- **THEN** (ENTONCES) ninguna respuesta contiene `30111222`, ni texto de evoluciones, ni el token en claro, y la salida del log tampoco contiene el token ni el DNI

### Requirement: Link no válido
Un token inexistente, revocado o vencido MUST responder 404 con Problem Details de tipo `/problems/link-no-valido` y la propiedad `motivo` (`INEXISTENTE`, `REVOCADO` o `VENCIDO`). Si el token es revocado o vencido, la respuesta SHALL incluir el contacto del consultorio (teléfono y email). Si es inexistente, MUST NOT incluir datos de ningún consultorio.

#### Scenario: Token revocado
- **GIVEN** (DADO) el token original de un turno del consultorio A que ya se reprogramó
- **WHEN** (CUANDO) se pide `GET /api/public/turnos/{token}` con ese token
- **THEN** (ENTONCES) la respuesta es 404 de tipo `/problems/link-no-valido`, con `motivo` = `REVOCADO` y el teléfono y el email del consultorio A

#### Scenario: Token vencido
- **GIVEN** (DADO) un token cuyo turno empezó hace un minuto
- **WHEN** (CUANDO) se pide `POST /api/public/turnos/{token}/confirmar`
- **THEN** (ENTONCES) la respuesta es 404 con `motivo` = `VENCIDO` y el turno no cambia

#### Scenario: Token inexistente
- **WHEN** (CUANDO) se pide la consulta con un texto que nunca se emitió como token
- **THEN** (ENTONCES) la respuesta es 404 con `motivo` = `INEXISTENTE` y sin datos de ningún consultorio

### Requirement: Confirmación por el paciente
`POST /api/public/turnos/{token}/confirmar` SHALL pasar a `CONFIRMADO` un turno `RESERVADO` hasta su inicio. La operación MUST ser idempotente: confirmar un turno ya confirmado responde 200 sin auditar ni encolar emails de nuevo (RN-TU-03, RN-EX-01). Confirmar un turno cancelado MUST responder 409.

#### Scenario: Primera confirmación
- **GIVEN** (DADO) un turno `RESERVADO` que empieza dentro de 2 h
- **WHEN** (CUANDO) el paciente lo confirma por token
- **THEN** (ENTONCES) la respuesta es 200 con el estado `CONFIRMADO` y hay una sola fila de auditoría `TURNO_CONFIRMADO` para ese turno

#### Scenario: Confirmación repetida
- **GIVEN** (DADO) un turno ya `CONFIRMADO` por token
- **WHEN** (CUANDO) se repite `POST .../confirmar` con el mismo token
- **THEN** (ENTONCES) la respuesta es 200 con el estado `CONFIRMADO`, no se agrega auditoría y no se encola ninguna notificación

#### Scenario: Confirmar un turno cancelado
- **GIVEN** (DADO) un turno `CANCELADO` cuyo token sigue vigente
- **WHEN** (CUANDO) se pide `POST .../confirmar`
- **THEN** (ENTONCES) la respuesta es 409 y el turno sigue `CANCELADO`

### Requirement: Plazo de 24 h para cancelar o reprogramar
Cancelar o reprogramar por token SHALL permitirse solo si el instante actual es anterior a `inicio − 24 h`, comparado en UTC (RN-TU-03, RN-EX-02). Fuera de ese plazo, la API MUST responder 409 con Problem Details de tipo `/problems/fuera-de-plazo`, el teléfono y el email del consultorio, y el turno MUST quedar sin cambios.

#### Scenario: Un minuto antes del límite
- **GIVEN** (DADO) un turno que empieza dentro de 24 h y 1 minuto
- **WHEN** (CUANDO) el paciente lo cancela por token
- **THEN** (ENTONCES) la operación se acepta

#### Scenario: Exactamente en el límite
- **GIVEN** (DADO) un turno que empieza exactamente dentro de 24 h
- **WHEN** (CUANDO) el paciente lo cancela por token
- **THEN** (ENTONCES) la respuesta es 409 de tipo `/problems/fuera-de-plazo`, con el contacto del consultorio, y el turno no cambia

#### Scenario: Límite en un consultorio con zona horaria distinta de UTC
- **GIVEN** (DADO) un consultorio en `America/Argentina/Buenos_Aires` y un turno el día 10 a las 09:00 local (12:00Z)
- **WHEN** (CUANDO) el paciente intenta reprogramarlo el día 9 a las 09:30 local (12:30Z)
- **THEN** (ENTONCES) la respuesta es 409 de tipo `/problems/fuera-de-plazo`, porque el límite era el día 9 a las 09:00 local

### Requirement: Cancelación por el paciente
`POST /api/public/turnos/{token}/cancelar`, dentro del plazo, SHALL pasar el turno a `CANCELADO` con `cancelado_por = PACIENTE`, liberar el horario (RN-TU-06) y encolar `TURNO_CANCELADO`, en una sola transacción. Un reintento sobre un turno ya `CANCELADO` MUST responder 200 sin auditar, liberar ni encolar de nuevo (RN-EX-01).

#### Scenario: Cancelación dentro del plazo
- **GIVEN** (DADO) un turno `RESERVADO` que empieza dentro de 3 días
- **WHEN** (CUANDO) el paciente lo cancela por token
- **THEN** (ENTONCES) la respuesta es 200 con el estado `CANCELADO`, el turno queda con `cancelado_por = PACIENTE`, se publica un aviso de turno liberado para su horario y hay una notificación `TURNO_CANCELADO` pendiente para el email del paciente

#### Scenario: Cancelación repetida
- **GIVEN** (DADO) un turno ya cancelado por el paciente
- **WHEN** (CUANDO) se repite `POST .../cancelar` con el mismo token
- **THEN** (ENTONCES) la respuesta es 200 con el estado `CANCELADO`, sin auditoría nueva, sin un segundo aviso de turno liberado y sin una segunda notificación `TURNO_CANCELADO`

### Requirement: Reprogramación por el paciente
`POST /api/public/turnos/{token}/reprogramar` con `nuevoInicio`, dentro del plazo, SHALL reprogramar el turno a ese horario con la misma prestación (RN-TU-05, RN-TU-07). El horario MUST estar disponible según las reglas públicas de reserva del consultorio. La respuesta SHALL devolver el turno nuevo sin el token en claro: el link nuevo viaja solo en el email `TURNO_REPROGRAMADO` (RN-SG-01).

#### Scenario: Reprogramación exitosa
- **GIVEN** (DADO) un turno `RESERVADO` que empieza dentro de 3 días y un horario libre para la misma prestación dentro de 5 días
- **WHEN** (CUANDO) el paciente lo reprograma a ese horario por token
- **THEN** (ENTONCES) la respuesta es 200 con el inicio y el fin del turno nuevo, el original queda `REPROGRAMADO`, el token usado falla como revocado y hay una notificación `TURNO_REPROGRAMADO` con un link `/t/` que resuelve al turno nuevo

#### Scenario: Horario nuevo ocupado
- **GIVEN** (DADO) un turno dentro del plazo y un horario que otro turno activo ocupa
- **WHEN** (CUANDO) el paciente intenta reprogramar a ese horario
- **THEN** (ENTONCES) la respuesta es 409, el turno original sigue en su estado y horario, su token sigue vigente y no se encola ninguna notificación

#### Scenario: Horario fuera de la disponibilidad pública
- **GIVEN** (DADO) un turno dentro del plazo
- **WHEN** (CUANDO) el paciente pide reprogramar a un horario fuera del horario de atención del consultorio
- **THEN** (ENTONCES) la respuesta es 409 y el turno original no cambia

#### Scenario: Reintento con el token ya rotado
- **GIVEN** (DADO) un turno que el paciente acaba de reprogramar
- **WHEN** (CUANDO) se repite `POST .../reprogramar` con el token original
- **THEN** (ENTONCES) la respuesta es 404 de tipo `/problems/link-no-valido`, con `motivo` = `REVOCADO`, y no se crea otro turno

### Requirement: Acciones del paciente auditadas
Confirmar, cancelar y reprogramar por token SHALL registrarse en `auditoria` con el estado previo e identificando que el actor es el paciente por link (RN-SG-02). La auditoría MUST NOT contener el token en claro.

#### Scenario: Cancelación auditada
- **WHEN** (CUANDO) el paciente cancela su turno por token
- **THEN** (ENTONCES) hay una fila de auditoría `TURNO_CANCELADO` con el estado previo y `canceladoPor` = `PACIENTE`, y ninguna columna contiene el token
