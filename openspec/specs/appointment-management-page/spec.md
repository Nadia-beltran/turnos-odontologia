# appointment-management-page Specification

## Purpose

Define la página `/t/{token}` con la que el paciente confirma, cancela o reprograma su turno desde el link del email, y el tratamiento del link no válido y del token en la URL.

## Requirements

### Requirement: Resumen del turno y acciones permitidas
La página `/t/{token}` SHALL pedir `GET /api/public/turnos/{token}` y mostrar el estado, la fecha, la hora, la prestación y la dirección del consultorio, y SHALL ofrecer solo las acciones que la API marque en `acciones`. Sin ninguna acción permitida, MUST mostrar el turno solo de lectura con un enlace para reservar otro.

#### Scenario: Turno reservado con margen
- **WHEN** la API devuelve estado `RESERVADO` con `confirmar`, `cancelar` y `reprogramar` en `true`
- **THEN** la página muestra "Confirmar asistencia", "Cambiar día u horario" y "Cancelar turno", y el texto con la fecha límite

#### Scenario: Turno cerrado
- **WHEN** la API devuelve estado `CANCELADO` con las tres acciones en `false`
- **THEN** la página muestra el turno tachado, el texto "Este turno ya no se puede modificar" y el enlace para reservar un turno nuevo, sin botones de acción

### Requirement: Confirmar asistencia
La acción "Confirmar asistencia" SHALL llamar a `POST /api/public/turnos/{token}/confirmar` y reflejar el estado `CONFIRMADO` con un mensaje de agradecimiento. Mientras se procesa, los botones MUST quedar deshabilitados. Confirmar un turno ya confirmado MUST NOT mostrar error.

#### Scenario: Confirmación
- **WHEN** el paciente pulsa "Confirmar asistencia" y la API responde el turno `CONFIRMADO`
- **THEN** la página muestra "¡Gracias por confirmar!" y el estado "Confirmado"

#### Scenario: Turno ya confirmado
- **WHEN** el paciente abre el link de un turno `CONFIRMADO`
- **THEN** la página lo muestra como confirmado, sin error

### Requirement: Cancelar con confirmación
"Cancelar turno" SHALL abrir una pantalla que pide confirmar antes de actuar, con "No, mantener el turno" como acción segura con el foco. Solo "Sí, cancelar turno" MUST llamar a `POST .../cancelar`. Al terminar, la página SHALL mostrar el turno cancelado y un enlace para reservar otro.

#### Scenario: Se arrepiente
- **WHEN** el paciente pulsa "Cancelar turno" y luego "No, mantener el turno"
- **THEN** vuelve al resumen y no se hace ninguna request de cancelación

#### Scenario: Cancelación confirmada
- **WHEN** el paciente pulsa "Cancelar turno" y luego "Sí, cancelar turno" y la API responde `CANCELADO`
- **THEN** la página muestra "Cancelamos tu turno" con el turno tachado y el enlace "Reservar otro turno"

### Requirement: Reprogramar
"Cambiar día u horario" SHALL mostrar la disponibilidad de la misma prestación (`slug` y `prestacionId` de la respuesta) para elegir un horario nuevo, mientras el turno actual sigue vigente. Al confirmar, MUST llamar a `POST .../reprogramar` con `nuevoInicio` y mostrar el turno nuevo e indicar que el link anterior deja de funcionar y que llega uno nuevo por email. Ante un 409 de horario ocupado, MUST informar que el turno original sigue reservado y permitir elegir otro horario.

#### Scenario: Reprogramación exitosa
- **WHEN** el paciente elige un horario nuevo y la API responde 200 con el turno nuevo
- **THEN** la página muestra "Cambiamos tu turno" con la fecha y la hora nuevas y el aviso del link nuevo por email

#### Scenario: Horario nuevo ocupado
- **WHEN** la API responde 409 `/problems/horario-ocupado` al reprogramar
- **THEN** la página muestra "Ese horario ya no está disponible" y aclara que el turno anterior sigue reservado

### Requirement: Menos de 24 horas
Cuando `acciones.cancelar` y `acciones.reprogramar` sean `false` pero `acciones.confirmar` sea `true`, la página SHALL mostrar "Faltan menos de 24 h", el teléfono del consultorio como enlace y la acción "Confirmar asistencia", sin los botones de cancelar ni cambiar. Si la API responde 409 `/problems/fuera-de-plazo` a una acción, la página MUST pasar a esta variante con el contacto recibido.

#### Scenario: Turno de mañana
- **WHEN** la API devuelve `confirmar: true`, `cancelar: false`, `reprogramar: false`
- **THEN** la página muestra "Confirmar asistencia" y "Llamar al <teléfono>", y no muestra "Cancelar turno" ni "Cambiar día u horario"

#### Scenario: Se venció el plazo con la página abierta
- **WHEN** el paciente pulsa "Cancelar turno" y la API responde 409 `/problems/fuera-de-plazo` con el contacto
- **THEN** la página muestra "Ya no se puede cancelar online" con el teléfono del consultorio

### Requirement: Link no válido
Ante un 404 `/problems/link-no-valido` en cualquier request de `/t/{token}`, la página SHALL mostrar "Este link no es válido" con una explicación, y, si la respuesta trae `contacto`, el teléfono como enlace. Sin contacto, MUST mostrar solo la marca de la aplicación y el texto. La página MUST NOT distinguir ante el paciente entre inexistente, vencido o revocado.

#### Scenario: Link revocado con contacto
- **WHEN** la API responde 404 con `motivo: REVOCADO` y el contacto del consultorio
- **THEN** la página muestra "Este link no es válido" y un enlace para llamar al teléfono del consultorio

#### Scenario: Link inexistente
- **WHEN** la API responde 404 sin `contacto`
- **THEN** la página muestra "Este link no es válido" con la marca de la aplicación y sin teléfono

### Requirement: Errores de red y política de referrer
Ante un error de red o del servidor, la página SHALL mostrar un aviso con un botón "Reintentar" y dejar claro que el turno no cambió. Toda la aplicación MUST declarar la política de referrer `no-referrer` en `index.html` y en los headers del servidor de Vite, para que el token de la URL no viaje a otros sitios.

#### Scenario: Falla de conexión
- **WHEN** la request de confirmar falla por red
- **THEN** la página muestra "No pudimos conectar" con el botón "Reintentar" y el resumen del turno sin cambios

#### Scenario: Política de referrer
- **WHEN** se inspecciona `frontend/index.html`
- **THEN** contiene `<meta name="referrer" content="no-referrer">`
