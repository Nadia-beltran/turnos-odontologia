# public-booking-page Specification

## Purpose

Define la página pública `/c/{slug}` con la que un paciente reserva un turno desde el celular sin cuenta: pasos, horarios, datos, errores y alternativas.

## Requirements

### Requirement: Reserva en tres pasos
La página `/c/{slug}` SHALL cargar el consultorio y sus prestaciones, y guiar al paciente por tres pasos con indicador de progreso: elegir prestación, elegir día y horario, y completar sus datos. El paso de día y horario MUST pedir la disponibilidad de la prestación elegida y mostrar los horarios del día seleccionado, con la hora y la fecha en la zona del consultorio. Cada paso MUST ofrecer volver al anterior sin perder lo elegido.

#### Scenario: Elegir prestación y horario
- **WHEN** el paciente abre `/c/estudio-perez`, elige "Limpieza" y luego un horario de un día con disponibilidad
- **THEN** la página pide `GET /api/public/c/estudio-perez/disponibilidad` con esa prestación y muestra el resumen del turno elegido en el paso de datos

#### Scenario: Volver al paso anterior
- **WHEN** el paciente está en el paso de datos y pulsa "Cambiar horario"
- **THEN** vuelve al paso de día y horario con su elección anterior conservada

### Requirement: Datos del paciente y validación
El paso de datos SHALL pedir nombre, apellido, DNI, email y teléfono, todos obligatorios, y enviarlos con la prestación y el inicio elegidos a `POST /api/public/c/{slug}/reservas`. La página MUST marcar los campos vacíos sin enviar, mostrar los errores por campo que devuelva la API (400) junto a su campo con el foco en el primero, y conservar lo escrito. Mientras la solicitud esté en curso, el botón MUST quedar deshabilitado y los campos de solo lectura.

#### Scenario: Campos vacíos
- **WHEN** el paciente envía el formulario sin completar el DNI
- **THEN** no se hace ninguna request y el campo DNI muestra "Completá este campo."

#### Scenario: DNI inválido según el servidor
- **WHEN** la API responde 400 con un error en el campo `dni`
- **THEN** el campo DNI muestra ese mensaje, tiene `aria-invalid="true"` y recibe el foco, y los demás valores se conservan

### Requirement: Confirmación de la reserva
Ante un 201, la página SHALL reemplazar el flujo por una confirmación con el nombre del paciente, la fecha, la hora, la prestación y la dirección del consultorio, e indicar que el link para gestionar el turno llega por email. La página MUST NOT mostrar ni guardar el token de gestión ni el DNI.

#### Scenario: Reserva creada
- **WHEN** la API responde 201 a la reserva
- **THEN** la página muestra "¡Listo, Lucía!" con la fecha y la hora del turno y el aviso del email, sin formulario

### Requirement: Horario ocupado con alternativas
Ante un 409 de tipo `/problems/horario-ocupado`, la página SHALL informar que el horario ya no está disponible y ofrecer las `alternativas` de la respuesta agrupadas por día, para reservar una con los mismos datos ya cargados. Si `alternativas` está vacía, MUST enlazar a la lista de espera y ofrecer ver otros días.

#### Scenario: Con alternativas
- **WHEN** la API responde 409 con tres horarios alternativos
- **THEN** la página muestra el aviso y los tres horarios; al elegir uno y confirmar, repite la reserva con los mismos datos del paciente

#### Scenario: Sin alternativas
- **WHEN** la API responde 409 con `alternativas` vacía
- **THEN** la página muestra el aviso, un enlace "Anotarme en la lista de espera" a `/c/{slug}/lista-espera` y un botón "Ver otros días"

### Requirement: Sin horarios disponibles
Si la prestación elegida no tiene horarios en el rango consultado, la página SHALL decirlo, permitir avanzar a un rango posterior y ofrecer un enlace a la lista de espera. El enlace MUST apuntar a `/c/{slug}/lista-espera`; la pantalla de inscripción no es parte de este change.

#### Scenario: Rango vacío
- **WHEN** la disponibilidad de la prestación elegida es una lista vacía
- **THEN** la página muestra "No hay horarios en los próximos días" y el enlace "Anotarme en la lista de espera"

### Requirement: Rechazos de negocio de la reserva
La página SHALL mostrar un mensaje propio, en tono directo y sin culpa, para cada rechazo: 422 `/problems/contactar-consultorio` (con el contacto del consultorio y la opción de revisar los datos), 422 `/problems/limite-turnos-dni`, 409 `/problems/reservas-no-disponibles` (con el contacto), 429 (esperar y reintentar) y 404 del consultorio (sin contacto). La página MUST NOT revelar si el DNI pertenece a un paciente existente.

#### Scenario: Apellido que no coincide
- **WHEN** la API responde 422 `/problems/contactar-consultorio` con el contacto del consultorio
- **THEN** la página muestra "No pudimos reservar online", un enlace para llamar al teléfono del contacto y el botón "Revisar mis datos"

#### Scenario: Consultorio sin reservas online
- **WHEN** `GET /api/public/c/{slug}` responde `aceptaReservas: false`
- **THEN** la página muestra "Por ahora no se puede reservar online" con el teléfono del consultorio y no muestra los pasos

#### Scenario: Consultorio inexistente
- **WHEN** la API responde 404 al cargar el consultorio
- **THEN** la página muestra "No encontramos ese consultorio" con la marca de la aplicación y sin datos de contacto
