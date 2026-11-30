# appointment-reminders Specification

## Purpose

Asegura que cada turno activo reciba un único recordatorio `horas_recordatorio` antes del inicio, con tiempo para que el paciente todavía pueda cancelar, y que nunca se recuerde un turno inactivo (RN-NO-02, DD-12).

## Requirements

### Requirement: Recordatorio programado al crear o reprogramar
Al crear un turno o al nacer el turno nuevo de una reprogramación, en la misma transacción, el sistema SHALL encolar un `RECORDATORIO` para el email del paciente con `programada_para = inicio − horas_recordatorio` del consultorio, vinculado a ese turno.

#### Scenario: Reserva con antelación suficiente
- **GIVEN** (DADO) un consultorio con `horas_recordatorio` = 48 y un paciente ficticio con email `paciente.ficticio@example.com`
- **WHEN** (CUANDO) se crea un turno que empieza dentro de 5 días a las 13:00Z
- **THEN** (ENTONCES) hay una notificación `RECORDATORIO` pendiente para ese email, vinculada al turno y programada 48 h antes de las 13:00Z de ese día

#### Scenario: Reprogramación
- **GIVEN** (DADO) un turno con su recordatorio pendiente
- **WHEN** (CUANDO) se reprograma a un horario dentro de 6 días
- **THEN** (ENTONCES) hay un `RECORDATORIO` pendiente vinculado al turno nuevo, programado `horas_recordatorio` antes de su inicio

### Requirement: Sin recordatorio para reservas de último momento
Si `inicio − horas_recordatorio` ya pasó al crear el turno o el turno nuevo de una reprogramación, MUST NOT encolarse ningún `RECORDATORIO` para ese turno: alcanza con el email de confirmación o de reprogramación, que ya trae el link (RN-NO-02).

#### Scenario: Reserva con menos antelación que el recordatorio
- **GIVEN** (DADO) un consultorio con `horas_recordatorio` = 48
- **WHEN** (CUANDO) se crea un turno que empieza dentro de 30 h
- **THEN** (ENTONCES) hay un `RESERVA_CONFIRMADA` encolado y ningún `RECORDATORIO` para ese turno

### Requirement: Contenido del recordatorio
El `RECORDATORIO` SHALL incluir la prestación, la fecha y la hora en la zona horaria del consultorio, la dirección del consultorio, el link `/t/{token}` vigente del turno y la fecha y hora límite para cancelar (`inicio − 24 h`, en la zona del consultorio). Su payload MUST NOT incluir DNI ni datos clínicos (RN-SG-06).

#### Scenario: Payload del recordatorio
- **GIVEN** (DADO) un consultorio en `America/Argentina/Buenos_Aires` y un turno de `Consulta` el día 10 a las 10:00 local
- **WHEN** (CUANDO) se encola su recordatorio
- **THEN** (ENTONCES) el payload tiene la prestación `Consulta`, la hora `10:00`, un link `/t/` que resuelve a ese turno y el límite para cancelar el día 9 a las `10:00`, y no contiene el DNI del paciente

#### Scenario: Plantillas disponibles
- **WHEN** (CUANDO) se renderiza un `RECORDATORIO`
- **THEN** (ENTONCES) existen su versión HTML y su versión de texto plano, y ambas muestran el link de gestión y el límite para cancelar

### Requirement: Recordatorio descartado al dejar de estar activo
Cuando un turno pasa a `CANCELADO` o `REPROGRAMADO`, quien sea el actor, el sistema SHALL descartar en la misma transacción su `RECORDATORIO` pendiente. Un recordatorio descartado MUST NOT enviarse.

#### Scenario: Cancelación por el consultorio
- **GIVEN** (DADO) un turno con su `RECORDATORIO` pendiente
- **WHEN** (CUANDO) el consultorio cancela el turno desde el panel
- **THEN** (ENTONCES) ese recordatorio queda `DESCARTADA` y al correr el procesamiento no se envía

#### Scenario: Reprogramación fallida
- **GIVEN** (DADO) un turno con su `RECORDATORIO` pendiente
- **WHEN** (CUANDO) una reprogramación falla porque el horario nuevo está ocupado
- **THEN** (ENTONCES) el recordatorio del turno original sigue `PENDIENTE`

### Requirement: Re-verificación antes de enviar
Al procesar un `RECORDATORIO` vencido, el sistema MUST volver a verificar el turno vinculado. Si el turno no está `RESERVADO` ni `CONFIRMADO`, o si ya empezó, el recordatorio SHALL quedar `DESCARTADA` sin enviarse (KB 11).

#### Scenario: Turno inactivo sin descarte previo
- **GIVEN** (DADO) un `RECORDATORIO` vencido y `PENDIENTE` cuyo turno está `CANCELADO`
- **WHEN** (CUANDO) corre el procesamiento
- **THEN** (ENTONCES) el servidor SMTP no recibe ese email y la notificación queda `DESCARTADA`

#### Scenario: Turno activo
- **GIVEN** (DADO) un `RECORDATORIO` vencido cuyo turno está `CONFIRMADO` y empieza dentro de 40 h
- **WHEN** (CUANDO) corre el procesamiento
- **THEN** (ENTONCES) el email se envía y la notificación queda `ENVIADA`

### Requirement: Marca de recordatorio enviado
Cuando un `RECORDATORIO` se envía, el sistema SHALL registrar en el turno vinculado la fecha de envío en UTC (`recordatorio_enviado_at`), en la misma transacción que lo marca `ENVIADA`. Un recordatorio descartado o fallido MUST NOT marcar el turno.

#### Scenario: Envío marca el turno
- **GIVEN** (DADO) un `RECORDATORIO` vencido de un turno activo
- **WHEN** (CUANDO) corre el procesamiento y el envío es exitoso
- **THEN** (ENTONCES) el turno tiene `recordatorio_enviado_at` igual a la fecha de envío de la notificación

#### Scenario: Envío fallido no marca
- **GIVEN** (DADO) un `RECORDATORIO` vencido de un turno activo y un servidor SMTP que rechaza el envío
- **WHEN** (CUANDO) corre el procesamiento
- **THEN** (ENTONCES) la notificación registra el fallo y el turno sigue sin `recordatorio_enviado_at`

### Requirement: Recordatorios aislados por consultorio
El recordatorio de un turno MUST quedar asociado al consultorio del turno y cumplir el aislamiento de `tenant-isolation`: desde el contexto de otro consultorio no se lista ni se descarta.

#### Scenario: Descarte ajeno
- **GIVEN** (DADO) un turno del consultorio B con su `RECORDATORIO` pendiente
- **WHEN** (CUANDO) una operación en el contexto del consultorio A intenta cancelar ese turno
- **THEN** (ENTONCES) la operación falla como turno inexistente y el recordatorio de B sigue `PENDIENTE`
