# appointment-lifecycle Specification

## Purpose

Define el turno como dato central del consultorio: impide en la propia base que un sillón tenga dos turnos activos superpuestos (salvo sobreturno), fija su duración al reservar, controla sus estados según RN-TU-01, deja auditada cada acción y avisa cuando un horario se libera.

## Requirements

### Requirement: Alta de turno
El sistema SHALL crear un turno en estado `RESERVADO` para un paciente y una prestación del consultorio del contexto, en el sillón de ese consultorio, con un origen (`ONLINE`, `CONSULTORIO` o `LISTA_ESPERA`) y la marca de sobreturno indicada. Un paciente o una prestación de otro consultorio, o inexistentes, MUST rechazarse sin crear nada.

#### Scenario: Turno manual
- **GIVEN** (DADO) el consultorio ficticio A con su sillón, un paciente ficticio y la prestación `Consulta` de 30 minutos
- **WHEN** (CUANDO) se crea un turno el 2026-12-01 a las 13:00Z con origen `CONSULTORIO`
- **THEN** (ENTONCES) el turno queda `RESERVADO`, en el sillón de A, sin sobreturno, de 13:00Z a 13:30Z

#### Scenario: Paciente de otro consultorio
- **GIVEN** (DADO) un paciente ficticio del consultorio B
- **WHEN** (CUANDO) una operación en el contexto de A intenta crear un turno para ese paciente
- **THEN** (ENTONCES) la operación falla como paciente inexistente y no se crea ningún turno

### Requirement: Duración fijada al reservar
El fin de un turno SHALL ser su inicio más la duración de la prestación en el momento de crearlo (RN-AG-03). Un cambio posterior de la duración de la prestación MUST NOT modificar los turnos existentes. La base SHALL rechazar un turno cuyo fin no sea posterior al inicio.

#### Scenario: Prestación modificada después
- **GIVEN** (DADO) un turno de `Limpieza` creado cuando duraba 45 minutos
- **WHEN** (CUANDO) la prestación pasa a durar 60 minutos
- **THEN** (ENTONCES) el turno conserva su fin original de 45 minutos

#### Scenario: Fin igual al inicio
- **WHEN** (CUANDO) se inserta por SQL un turno con fin igual a su inicio
- **THEN** (ENTONCES) la base rechaza la inserción

### Requirement: Sin turnos activos superpuestos en un sillón
La base SHALL rechazar un turno activo (`RESERVADO`, `CONFIRMADO`, `ATENDIDO` o `AUSENTE`) que no sea sobreturno y se superponga con otro turno activo no sobreturno del mismo sillón (RN-AG-01, DD-04). Los rangos son semiabiertos: un turno que empieza cuando otro termina no se superpone. Un alta rechazada por esta regla MUST informarse como horario ocupado.

#### Scenario: Turno superpuesto
- **GIVEN** (DADO) un turno `RESERVADO` de 10:00Z a 10:30Z en el sillón de A
- **WHEN** (CUANDO) se crea otro turno sin sobreturno de 10:15Z a 10:45Z en el mismo sillón
- **THEN** (ENTONCES) el alta falla como horario ocupado y no se crea el segundo turno

#### Scenario: Turnos contiguos
- **GIVEN** (DADO) un turno `RESERVADO` de 10:00Z a 10:30Z en el sillón de A
- **WHEN** (CUANDO) se crea otro turno de 10:30Z a 11:00Z
- **THEN** (ENTONCES) el alta se acepta

#### Scenario: Horario liberado por cancelación
- **GIVEN** (DADO) un turno de 10:00Z a 10:30Z que pasó a `CANCELADO`
- **WHEN** (CUANDO) se crea otro turno de 10:00Z a 10:30Z en el mismo sillón
- **THEN** (ENTONCES) el alta se acepta

#### Scenario: Turno registrado como ausente sigue ocupando
- **GIVEN** (DADO) un turno de 10:00Z a 10:30Z marcado `AUSENTE`
- **WHEN** (CUANDO) se crea otro turno sin sobreturno de 10:00Z a 10:30Z
- **THEN** (ENTONCES) el alta falla como horario ocupado

#### Scenario: Insert directo superpuesto
- **GIVEN** (DADO) un turno activo de 10:00Z a 10:30Z
- **WHEN** (CUANDO) se inserta por SQL, sin pasar por la aplicación, otro turno activo no sobreturno de 10:00Z a 10:30Z en el mismo sillón
- **THEN** (ENTONCES) la base rechaza la inserción

### Requirement: Sobreturno permitido
Un turno marcado como sobreturno SHALL poder superponerse con cualquier otro turno del sillón, incluido otro sobreturno (RN-AG-01). El sobreturno queda marcado como tal.

#### Scenario: Sobreturno sobre un turno activo
- **GIVEN** (DADO) un turno `CONFIRMADO` de 10:00Z a 10:30Z
- **WHEN** (CUANDO) se crea un sobreturno de 10:00Z a 10:30Z en el mismo sillón
- **THEN** (ENTONCES) el alta se acepta y el turno nuevo queda marcado como sobreturno

#### Scenario: Turno común sobre un sobreturno
- **GIVEN** (DADO) solo un sobreturno de 10:00Z a 10:30Z en el sillón
- **WHEN** (CUANDO) se crea un turno común de 10:00Z a 10:30Z
- **THEN** (ENTONCES) el alta se acepta

### Requirement: Altas concurrentes por el mismo horario
Cuando dos altas de turnos comunes superpuestos en el mismo sillón se ejecutan al mismo tiempo, exactamente una SHALL confirmarse y la otra MUST fallar como horario ocupado.

#### Scenario: Dos hilos por el mismo horario
- **GIVEN** (DADO) el sillón de A libre de 10:00Z a 10:30Z
- **WHEN** (CUANDO) dos hilos crean a la vez un turno común de 10:00Z a 10:30Z para dos pacientes ficticios distintos
- **THEN** (ENTONCES) queda exactamente un turno activo en ese horario y el otro hilo recibe el error de horario ocupado

### Requirement: Transiciones de estado válidas
Un turno SHALL cambiar de estado solo según RN-TU-01: `RESERVADO` → `CONFIRMADO`; `RESERVADO` o `CONFIRMADO` → `CANCELADO`, `REPROGRAMADO`, `ATENDIDO` o `AUSENTE`; y `ATENDIDO` ↔ `AUSENTE` como corrección. Una cancelación MUST registrar quién canceló (`PACIENTE`, `CONSULTORIO` o `SISTEMA`) y cuándo.

#### Scenario: Confirmación
- **GIVEN** (DADO) un turno `RESERVADO`
- **WHEN** (CUANDO) se confirma
- **THEN** (ENTONCES) el turno queda `CONFIRMADO`

#### Scenario: Cancelación por el paciente
- **GIVEN** (DADO) un turno `CONFIRMADO`
- **WHEN** (CUANDO) se cancela con actor `PACIENTE`
- **THEN** (ENTONCES) el turno queda `CANCELADO` con `cancelado_por` `PACIENTE` y la fecha de cancelación

### Requirement: Transiciones inválidas rechazadas
Cualquier cambio de estado fuera de RN-TU-01 MUST rechazarse sin modificar el turno. `CANCELADO` y `REPROGRAMADO` son estados finales.

#### Scenario: Confirmar un turno cancelado
- **GIVEN** (DADO) un turno `CANCELADO`
- **WHEN** (CUANDO) se intenta confirmar
- **THEN** (ENTONCES) la operación falla como transición inválida y el turno sigue `CANCELADO`

#### Scenario: Cancelar un turno atendido
- **GIVEN** (DADO) un turno `ATENDIDO`
- **WHEN** (CUANDO) se intenta cancelar
- **THEN** (ENTONCES) la operación falla como transición inválida y el turno sigue `ATENDIDO`

#### Scenario: Reprogramar un turno ya reprogramado
- **GIVEN** (DADO) un turno `REPROGRAMADO`
- **WHEN** (CUANDO) se intenta reprogramar otra vez
- **THEN** (ENTONCES) la operación falla como transición inválida y no se crea ningún turno

### Requirement: Confirmación idempotente
Confirmar un turno que ya está `CONFIRMADO` SHALL dejarlo confirmado sin error y sin registrar otra acción (RN-EX-01).

#### Scenario: Confirmar dos veces
- **GIVEN** (DADO) un turno `CONFIRMADO`
- **WHEN** (CUANDO) se confirma otra vez
- **THEN** (ENTONCES) la operación termina sin error, el turno sigue `CONFIRMADO` y no se agrega una fila de auditoría

### Requirement: Asistencia solo después del inicio
Un turno `RESERVADO` o `CONFIRMADO` SHALL poder pasar a `ATENDIDO` o `AUSENTE` solo desde su hora de inicio (RN-TU-01, RN-AS-01). Antes del inicio, el registro MUST rechazarse sin cambios. La corrección entre `ATENDIDO` y `AUSENTE` SHALL estar permitida y quedar auditada con el estado previo.

#### Scenario: Asistencia después del inicio
- **GIVEN** (DADO) un turno `CONFIRMADO` que empezó hace 10 minutos
- **WHEN** (CUANDO) se registra `ATENDIDO`
- **THEN** (ENTONCES) el turno queda `ATENDIDO`

#### Scenario: Asistencia un minuto antes
- **GIVEN** (DADO) un turno `RESERVADO` que empieza dentro de 1 minuto
- **WHEN** (CUANDO) se registra `AUSENTE`
- **THEN** (ENTONCES) la operación falla y el turno sigue `RESERVADO`

#### Scenario: Asistencia en el instante de inicio
- **GIVEN** (DADO) un turno `CONFIRMADO` cuyo inicio es exactamente el instante actual
- **WHEN** (CUANDO) se registra `ATENDIDO`
- **THEN** (ENTONCES) el turno queda `ATENDIDO`

#### Scenario: Corrección de ausente a atendido
- **GIVEN** (DADO) un turno `AUSENTE`
- **WHEN** (CUANDO) se corrige a `ATENDIDO`
- **THEN** (ENTONCES) el turno queda `ATENDIDO` y existe una fila de auditoría con el estado previo `AUSENTE`

### Requirement: Reprogramación atómica
Reprogramar un turno `RESERVADO` o `CONFIRMADO` SHALL crear, en una sola transacción, un turno nuevo `RESERVADO` con el mismo paciente y prestación que referencia al original, y pasar el original a `REPROGRAMADO` (RN-TU-05). Si el horario nuevo está ocupado, MUST fallar y dejar el original intacto. El horario del propio turno original no cuenta como ocupado.

#### Scenario: Reprogramación exitosa
- **GIVEN** (DADO) un turno `CONFIRMADO` de 10:00Z a 10:30Z
- **WHEN** (CUANDO) se reprograma al día siguiente a las 15:00Z
- **THEN** (ENTONCES) el original queda `REPROGRAMADO` y existe un turno `RESERVADO` de 15:00Z a 15:30Z que lo referencia como origen

#### Scenario: Horario nuevo ocupado
- **GIVEN** (DADO) un turno `CONFIRMADO` a reprogramar y otro turno activo de otro paciente a las 15:00Z
- **WHEN** (CUANDO) se reprograma a las 15:00Z
- **THEN** (ENTONCES) la operación falla como horario ocupado, el original sigue `CONFIRMADO` y no se crea ningún turno

#### Scenario: Corrimiento dentro del propio horario
- **GIVEN** (DADO) un turno `RESERVADO` de 10:00Z a 10:30Z sin otros turnos cerca
- **WHEN** (CUANDO) se reprograma a las 10:15Z
- **THEN** (ENTONCES) la reprogramación se acepta y el turno nuevo va de 10:15Z a 10:45Z

### Requirement: Cambios de estado concurrentes
Dos cambios de estado simultáneos sobre el mismo turno MUST NOT pisarse en silencio: si ambos partieron de la misma versión, el segundo en confirmarse falla por conflicto de concurrencia.

#### Scenario: Cancelación y confirmación a la vez
- **GIVEN** (DADO) un turno `RESERVADO` leído por dos operaciones
- **WHEN** (CUANDO) una lo cancela y la otra lo confirma a la vez
- **THEN** (ENTONCES) solo una se confirma, la otra falla por conflicto de concurrencia y el turno queda en el estado de la que se confirmó

### Requirement: Turnos sin borrado físico
Los turnos MUST NOT eliminarse (RN-TU-08). El sistema SHALL ofrecer solo cambios de estado.

#### Scenario: Turno cancelado conservado
- **GIVEN** (DADO) un turno que pasó a `CANCELADO`
- **WHEN** (CUANDO) se consulta por su id en su consultorio
- **THEN** (ENTONCES) el turno sigue existiendo con estado `CANCELADO`

### Requirement: Aviso de turno liberado
Cuando un turno pasa a `CANCELADO` o `REPROGRAMADO`, quien sea el actor, el sistema SHALL emitir un aviso de turno liberado con el consultorio, el turno, el sillón, el paciente, la prestación, el inicio, el fin, si era sobreturno y el motivo (RN-TU-06). Los interesados que reaccionan después del commit MUST NOT recibir el aviso si la transacción se revierte.

#### Scenario: Cancelación avisa
- **GIVEN** (DADO) un turno `RESERVADO` de 10:00Z a 10:30Z
- **WHEN** (CUANDO) se cancela con actor `CONSULTORIO` y la transacción se confirma
- **THEN** (ENTONCES) un interesado posterior al commit recibe un aviso con ese turno, de 10:00Z a 10:30Z, motivo `CANCELADO`

#### Scenario: Reprogramación avisa por el horario original
- **WHEN** (CUANDO) se reprograma un turno de 10:00Z a 10:30Z a otro día
- **THEN** (ENTONCES) el aviso lleva el turno original, de 10:00Z a 10:30Z, motivo `REPROGRAMADO`

#### Scenario: Transacción revertida
- **GIVEN** (DADO) una cancelación cuya transacción falla después de cancelar
- **WHEN** (CUANDO) la transacción se revierte
- **THEN** (ENTONCES) ningún interesado posterior al commit recibe el aviso y el turno sigue `RESERVADO`

#### Scenario: Confirmación no avisa
- **WHEN** (CUANDO) se confirma un turno
- **THEN** (ENTONCES) no se emite ningún aviso de turno liberado

### Requirement: Acciones sobre turnos auditadas
Cada alta, confirmación, cancelación, reprogramación, registro y corrección de asistencia SHALL dejar una fila en `auditoria`, en la misma transacción, con la acción, la entidad `turno`, su id y el estado previo (RN-SG-02). Una operación rechazada MUST NOT dejar fila. Los logs MUST NOT contener datos del paciente, solo identificadores.

#### Scenario: Cancelación auditada
- **WHEN** (CUANDO) se cancela un turno `CONFIRMADO`
- **THEN** (ENTONCES) existe una fila `TURNO_CANCELADO` con la entidad `turno`, su id y el estado previo `CONFIRMADO`

#### Scenario: Reprogramación auditada
- **WHEN** (CUANDO) se reprograma un turno
- **THEN** (ENTONCES) existe una fila `TURNO_REPROGRAMADO` del turno original que incluye el id del turno nuevo

#### Scenario: Alta rechazada sin auditoría
- **WHEN** (CUANDO) un alta falla como horario ocupado
- **THEN** (ENTONCES) no queda ninguna fila de auditoría de esa alta

### Requirement: Turnos afectados por un bloqueo
Al crear un bloqueo, la respuesta SHALL listar los turnos activos (`RESERVADO`, `CONFIRMADO`, `ATENDIDO` o `AUSENTE`), incluidos los sobreturnos, del consultorio del contexto que se superponen con el rango semiabierto del bloqueo, ordenados por inicio, con id, inicio, nombre y apellido del paciente y nombre de la prestación. El bloqueo MUST NOT cancelar ni modificar esos turnos (RN-AG-06). La lista MUST NOT incluir DNI, datos de contacto ni datos clínicos (RN-SG-06).

#### Scenario: Feriado sobre un turno activo
- **GIVEN** (DADO) en el consultorio A un turno `CONFIRMADO` del paciente ficticio `Paciente Ficticio` para `Consulta`, el 2026-12-25 de 13:00Z a 13:30Z
- **WHEN** (CUANDO) el odontólogo crea un bloqueo `FERIADO` del 2026-12-25T00:00 al 2026-12-26T00:00 en la hora local del consultorio
- **THEN** (ENTONCES) la respuesta es 201, `turnosAfectados` contiene ese turno con su id, su inicio, `Paciente Ficticio` y `Consulta`, y el turno sigue `CONFIRMADO`

#### Scenario: Turnos cancelados y contiguos fuera de la lista
- **GIVEN** (DADO) un bloqueo a crear de 13:00Z a 14:00Z, un turno `CANCELADO` de 13:00Z a 13:30Z, un turno `RESERVADO` de 12:30Z a 13:00Z y otro de 14:00Z a 14:30Z
- **WHEN** (CUANDO) se crea el bloqueo
- **THEN** (ENTONCES) `turnosAfectados` está vacía

#### Scenario: Superposición parcial y sobreturno
- **GIVEN** (DADO) un turno `RESERVADO` de 12:45Z a 13:15Z y un sobreturno `CONFIRMADO` de 13:30Z a 14:00Z
- **WHEN** (CUANDO) se crea un bloqueo de 13:00Z a 14:00Z
- **THEN** (ENTONCES) `turnosAfectados` contiene los dos turnos, primero el de 12:45Z

#### Scenario: Turno de otro consultorio
- **GIVEN** (DADO) un turno activo del consultorio B el 2026-12-25 de 13:00Z a 13:30Z
- **WHEN** (CUANDO) el odontólogo de A crea un bloqueo que cubre ese horario
- **THEN** (ENTONCES) `turnosAfectados` no incluye el turno de B

### Requirement: Turnos aislados por consultorio
Los turnos MUST cumplir el aislamiento entre consultorios de `tenant-isolation`: un turno de otro consultorio no se lista, no se encuentra por id y no cambia de estado.

#### Scenario: Cancelación ajena
- **GIVEN** (DADO) un turno del consultorio B
- **WHEN** (CUANDO) una operación en el contexto de A intenta cancelarlo por su id
- **THEN** (ENTONCES) la operación falla como turno inexistente y el turno de B no cambia

#### Scenario: Mismo horario en dos consultorios
- **GIVEN** (DADO) un turno activo de 10:00Z a 10:30Z en el sillón de A
- **WHEN** (CUANDO) se crea un turno de 10:00Z a 10:30Z en el sillón de B
- **THEN** (ENTONCES) el alta se acepta, porque son sillones distintos

### Requirement: Token de gestión al crear un turno
Cada turno creado por un alta (carga manual, reserva online u oferta de lista de espera) SHALL tener un token de gestión vigente emitido en la misma transacción, que va en el email de confirmación. Como en la reprogramación (RN-TU-07), solo se guarda su hash (RN-SG-01).

#### Scenario: Alta con token
- **WHEN** (CUANDO) se crea un turno
- **THEN** (ENTONCES) existe un token de gestión vigente para ese turno y en la base solo está su hash

### Requirement: Emails al paciente por cambios del turno
En la misma transacción del cambio, el sistema SHALL encolar en el outbox un email al email del paciente (RN-NO-01): `RESERVA_CONFIRMADA` al crear un turno, con prestación, fecha y hora en la zona del consultorio, dirección del consultorio y el link `/t/{token}`; `TURNO_CANCELADO` al cancelarlo, quien sea el actor, con el turno cancelado y el link para volver a reservar `/c/{slug}`; y `TURNO_REPROGRAMADO` al reprogramarlo, con los datos del turno nuevo y su link `/t/{token}` nuevo.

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

### Requirement: Límites de los emails del turno
Si la transacción del cambio se revierte, MUST NOT quedar ningún email encolado. El payload de los emails del turno MUST NOT incluir DNI ni datos clínicos (RN-SG-06). Confirmar un turno y registrar asistencia MUST NOT encolar emails.

#### Scenario: Alta rechazada sin email
- **WHEN** (CUANDO) un alta falla como horario ocupado
- **THEN** (ENTONCES) no queda ninguna notificación encolada de esa alta

#### Scenario: Asistencia sin email
- **WHEN** (CUANDO) se registra `ATENDIDO` en un turno
- **THEN** (ENTONCES) no se encola ninguna notificación
