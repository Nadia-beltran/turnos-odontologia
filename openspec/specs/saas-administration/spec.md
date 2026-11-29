# saas-administration Specification

## Purpose

Permite al `ADMIN_SAAS` operar la plataforma: listar consultorios, cambiar su plan, suspenderlos y reactivarlos con auditoría, y ver métricas agregadas y el consumo de la cuota de email, sin acceder nunca a datos de pacientes (RN-PL-02, RN-MT-03, RN-SG-03).

## Requirements

### Requirement: API de administración solo para ADMIN_SAAS
Toda ruta bajo `/api/admin/` SHALL exigir una sesión con rol `ADMIN_SAAS`. Sin sesión MUST responder 401 y con otro rol MUST responder 403, en formato Problem Details, sin ejecutar la operación.

#### Scenario: Administrador con sesión
- **GIVEN** (DADO) una sesión del `ADMIN_SAAS` ficticio `admin@ejemplo.test`
- **WHEN** (CUANDO) pide `GET /api/admin/consultorios`
- **THEN** (ENTONCES) recibe 200

#### Scenario: Odontólogo en la API de administración
- **GIVEN** (DADO) una sesión de un `ODONTOLOGO` del consultorio ficticio A
- **WHEN** (CUANDO) pide `GET /api/admin/consultorios`, `GET /api/admin/metricas` o `PATCH /api/admin/consultorios/{id}`
- **THEN** (ENTONCES) recibe 403 y el consultorio no cambia

#### Scenario: Sin sesión
- **WHEN** (CUANDO) una request anónima pide `GET /api/admin/metricas`
- **THEN** (ENTONCES) recibe 401

#### Scenario: Cambio sin token CSRF
- **GIVEN** (DADO) una sesión del `ADMIN_SAAS`
- **WHEN** (CUANDO) envía `PATCH /api/admin/consultorios/{id}` sin el token CSRF
- **THEN** (ENTONCES) recibe 403 y el consultorio no cambia

### Requirement: Listado de consultorios
`GET /api/admin/consultorios` SHALL devolver todos los consultorios, de cualquier estado, ordenados por fecha de alta descendente. Cada elemento MUST tener solo `id`, `nombre`, `slug`, `emailContacto`, `plan`, `estado` y `creadoEn` (UTC).

#### Scenario: Consultorios de varios estados
- **GIVEN** (DADO) los consultorios ficticios A (`ACTIVO`, `GRATUITO`), B (`PENDIENTE_VERIFICACION`) y C (`SUSPENDIDO`, `PAGO`)
- **WHEN** (CUANDO) el `ADMIN_SAAS` pide el listado
- **THEN** (ENTONCES) recibe los tres con su plan y estado, del más nuevo al más viejo

#### Scenario: Plataforma sin consultorios
- **GIVEN** (DADO) una base sin consultorios
- **WHEN** (CUANDO) el `ADMIN_SAAS` pide el listado
- **THEN** (ENTONCES) recibe 200 con una lista vacía

### Requirement: Cambio de plan
`PATCH /api/admin/consultorios/{id}` con `plan` SHALL cambiar el plan del consultorio a `GRATUITO` o `PAGO` y responder 200 con el consultorio actualizado, con los mismos campos del listado.

#### Scenario: Pasar a plan pago
- **GIVEN** (DADO) el consultorio ficticio A en plan `GRATUITO`
- **WHEN** (CUANDO) el `ADMIN_SAAS` envía `{"plan":"PAGO"}`
- **THEN** (ENTONCES) recibe 200 con `plan` `PAGO` y el consultorio queda en plan `PAGO`

#### Scenario: Plan inexistente
- **WHEN** (CUANDO) el `ADMIN_SAAS` envía `{"plan":"PREMIUM"}`
- **THEN** (ENTONCES) recibe 400 y el plan no cambia

#### Scenario: Consultorio inexistente
- **WHEN** (CUANDO) el `ADMIN_SAAS` envía un cambio para un id que no existe
- **THEN** (ENTONCES) recibe 404

#### Scenario: Cuerpo sin cambios
- **WHEN** (CUANDO) el `ADMIN_SAAS` envía `{}`
- **THEN** (ENTONCES) recibe 400 y el consultorio no cambia

### Requirement: Suspensión y reactivación
Con `estado`, el mismo `PATCH` SHALL suspender un consultorio `ACTIVO` (`SUSPENDIDO`) o reactivar uno `SUSPENDIDO` (`ACTIVO`). Cualquier otra transición MUST responder 409 sin cambios, y un `estado` distinto de `ACTIVO` o `SUSPENDIDO` MUST responder 400.

#### Scenario: Suspender un consultorio activo
- **GIVEN** (DADO) el consultorio ficticio A `ACTIVO`
- **WHEN** (CUANDO) el `ADMIN_SAAS` envía `{"estado":"SUSPENDIDO"}`
- **THEN** (ENTONCES) recibe 200 con `estado` `SUSPENDIDO`

#### Scenario: Reactivar un consultorio suspendido
- **GIVEN** (DADO) el consultorio ficticio C `SUSPENDIDO`
- **WHEN** (CUANDO) el `ADMIN_SAAS` envía `{"estado":"ACTIVO"}`
- **THEN** (ENTONCES) recibe 200 con `estado` `ACTIVO`

#### Scenario: Suspender un consultorio sin verificar
- **GIVEN** (DADO) el consultorio ficticio B `PENDIENTE_VERIFICACION`
- **WHEN** (CUANDO) el `ADMIN_SAAS` envía `{"estado":"SUSPENDIDO"}` o `{"estado":"ACTIVO"}`
- **THEN** (ENTONCES) recibe 409 y B sigue `PENDIENTE_VERIFICACION`

#### Scenario: Estado no administrable
- **WHEN** (CUANDO) el `ADMIN_SAAS` envía `{"estado":"PENDIENTE_VERIFICACION"}`
- **THEN** (ENTONCES) recibe 400 y el estado no cambia

#### Scenario: Plan y estado en la misma request con transición inválida
- **GIVEN** (DADO) el consultorio B `PENDIENTE_VERIFICACION` en plan `GRATUITO`
- **WHEN** (CUANDO) el `ADMIN_SAAS` envía `{"plan":"PAGO","estado":"SUSPENDIDO"}`
- **THEN** (ENTONCES) recibe 409 y B no cambia ni de plan ni de estado

### Requirement: Valor igual al actual sin cambios
Un `plan` o `estado` igual al actual SHALL responder 200 con el consultorio sin modificar y MUST NOT generar una fila de auditoría.

#### Scenario: Suspender dos veces
- **GIVEN** (DADO) el consultorio C ya `SUSPENDIDO`
- **WHEN** (CUANDO) el `ADMIN_SAAS` envía `{"estado":"SUSPENDIDO"}`
- **THEN** (ENTONCES) recibe 200, C sigue `SUSPENDIDO` y no se agrega ninguna fila de auditoría

### Requirement: Efecto de la suspensión
Un consultorio `SUSPENDIDO` SHALL dejar de aceptar reservas online y sus emails pendientes MUST quedar `PENDIENTE` sin enviarse; al reactivarlo, vuelve a aceptar reservas y sus emails pendientes se envían (RN-MT-03).

#### Scenario: Reserva en un consultorio recién suspendido
- **GIVEN** (DADO) el consultorio A recién suspendido por el `ADMIN_SAAS`
- **WHEN** (CUANDO) un paciente ficticio intenta reservar en `/api/public/c/{slug}/reservas`
- **THEN** (ENTONCES) la reserva se rechaza como en cualquier consultorio que no está `ACTIVO`

#### Scenario: Emails pendientes al reactivar
- **GIVEN** (DADO) una notificación `PENDIENTE` vencida del consultorio A, que quedó sin enviar mientras estaba suspendido
- **WHEN** (CUANDO) el `ADMIN_SAAS` reactiva A y corre el envío del outbox
- **THEN** (ENTONCES) la notificación se envía

### Requirement: Cambios de administración auditados
Cada cambio efectivo de plan o estado SHALL registrar en `auditoria`, en la misma transacción, una fila con la acción `CONSULTORIO_PLAN_CAMBIADO`, `CONSULTORIO_SUSPENDIDO` o `CONSULTORIO_REACTIVADO`, el consultorio afectado, el actor `USUARIO` con el id del `ADMIN_SAAS`, la IP y el valor anterior y el nuevo.

#### Scenario: Auditoría de una suspensión
- **GIVEN** (DADO) el consultorio A `ACTIVO`, desde la IP 192.0.2.20
- **WHEN** (CUANDO) el `ADMIN_SAAS` lo suspende
- **THEN** (ENTONCES) existe una fila `CONSULTORIO_SUSPENDIDO` con el consultorio A, el usuario del `ADMIN_SAAS`, la IP 192.0.2.20 y el detalle `{"anterior":"ACTIVO","nuevo":"SUSPENDIDO"}`

#### Scenario: Plan y estado en la misma request
- **GIVEN** (DADO) el consultorio A `ACTIVO` en plan `GRATUITO`
- **WHEN** (CUANDO) el `ADMIN_SAAS` envía `{"plan":"PAGO","estado":"SUSPENDIDO"}`
- **THEN** (ENTONCES) quedan dos filas, `CONSULTORIO_PLAN_CAMBIADO` y `CONSULTORIO_SUSPENDIDO`, y A queda `SUSPENDIDO` en plan `PAGO`

#### Scenario: Cambio rechazado sin auditoría
- **WHEN** (CUANDO) un `PATCH` responde 400, 404 o 409
- **THEN** (ENTONCES) no se agrega ninguna fila de auditoría

### Requirement: Métricas de plataforma
`GET /api/admin/metricas` SHALL devolver solo números agregados: consultorios por estado; turnos activos por mes de inicio y emails enviados y fallidos por mes, de los últimos 6 meses calendario en UTC incluido el actual; y, para hoy (UTC), enviados, pendientes vencidos, cuota diaria y porcentaje usado.

#### Scenario: Métricas con datos de dos consultorios
- **GIVEN** (DADO) el consultorio A con 3 turnos activos y 1 cancelado este mes, y el consultorio B con 2 turnos activos este mes
- **AND** (Y) 4 emails enviados hoy y 1 fallido este mes, entre ambos, con una cuota diaria configurada de 300
- **WHEN** (CUANDO) el `ADMIN_SAAS` pide las métricas
- **THEN** (ENTONCES) el mes actual muestra 5 turnos, 4 emails enviados y 1 fallido, y la cuota de hoy muestra 4 de 300 (1 %)

#### Scenario: Meses sin actividad
- **GIVEN** (DADO) una plataforma sin turnos ni emails
- **WHEN** (CUANDO) el `ADMIN_SAAS` pide las métricas
- **THEN** (ENTONCES) recibe los 6 meses, cada uno con 0 turnos, 0 enviados y 0 fallidos, y la cuota de hoy en 0 %

#### Scenario: Cuota superada
- **GIVEN** (DADO) una cuota diaria configurada de 2 y 3 emails enviados hoy
- **WHEN** (CUANDO) el `ADMIN_SAAS` pide las métricas
- **THEN** (ENTONCES) la cuota de hoy muestra 3 de 2 (150 %), sin recortar el valor

### Requirement: Sin datos de pacientes en la administración
Ninguna respuesta de `/api/admin/` SHALL contener datos de pacientes ni de la ficha clínica (nombre, apellido, DNI, email, teléfono, notas, odontograma o evoluciones), y el `ADMIN_SAAS` MUST seguir sin acceso a las APIs de pacientes, agenda y turnos del consultorio (RN-SG-03).

#### Scenario: Respuestas sin datos del paciente ficticio
- **GIVEN** (DADO) el consultorio A con el paciente ficticio "Zoe Prueba-Admin", DNI 99000111, email `zoe.paciente@ejemplo.test` y teléfono `+54 11 0000-0001`, con un turno y un email de confirmación encolado a su dirección
- **WHEN** (CUANDO) el `ADMIN_SAAS` pide el listado, las métricas y un `PATCH` de A
- **THEN** (ENTONCES) ninguna de las respuestas contiene el nombre, el apellido, el DNI, el email ni el teléfono del paciente

#### Scenario: Campos del listado acotados
- **WHEN** (CUANDO) el `ADMIN_SAAS` pide el listado de consultorios
- **THEN** (ENTONCES) cada elemento tiene exactamente las claves `id`, `nombre`, `slug`, `emailContacto`, `plan`, `estado` y `creadoEn`

#### Scenario: Administrador en la API de pacientes
- **GIVEN** (DADO) una sesión del `ADMIN_SAAS`
- **WHEN** (CUANDO) pide la API de pacientes o la agenda de turnos del consultorio
- **THEN** (ENTONCES) recibe 403 y no recibe ningún dato de pacientes
