# online-booking Specification

## Purpose

Permite que un paciente sin cuenta consulte un consultorio por su slug público y reserve un turno online, respetando las reglas antiabuso, el estado y el plan del consultorio y el límite de tasa de las rutas públicas.

## Requirements

### Requirement: Consultorio resuelto solo por el slug
Las rutas `/api/public/c/{slug}/**` SHALL funcionar sin sesión y resolver el consultorio únicamente por el slug de la URL (RN-MT-02). Todo dato leído o escrito SHALL pertenecer a ese consultorio. Un slug inexistente MUST responder 404. Ningún campo enviado por el cliente MUST poder elegir otro consultorio.

#### Scenario: Slug inexistente
- **WHEN** (CUANDO) se pide `GET /api/public/c/no-existe`
- **THEN** (ENTONCES) la respuesta es 404 en formato Problem Details

#### Scenario: Prestación de otro consultorio
- **GIVEN** (DADO) los consultorios ficticios A (`consultorio-prueba-a`) y B, y una prestación reservable de B
- **WHEN** (CUANDO) se pide la disponibilidad de A con el id de esa prestación
- **THEN** (ENTONCES) la respuesta es 404

### Requirement: Datos públicos del consultorio
`GET /api/public/c/{slug}` SHALL devolver nombre, dirección, teléfono, email de contacto, zona horaria y `aceptaReservas`. `aceptaReservas` SHALL ser falso si el consultorio no está `ACTIVO` (RN-MT-03, RN-AU-02) o superó el límite mensual de su plan (RN-PL-01). La respuesta MUST NOT incluir datos de pacientes ni la configuración interna del consultorio.

#### Scenario: Consultorio activo
- **GIVEN** (DADO) el consultorio ficticio A `ACTIVO` y dentro del límite del plan
- **WHEN** (CUANDO) se pide `GET /api/public/c/consultorio-prueba-a`
- **THEN** (ENTONCES) la respuesta es 200 con su nombre, contacto, zona horaria y `aceptaReservas` verdadero

#### Scenario: Consultorio suspendido
- **GIVEN** (DADO) el consultorio A `SUSPENDIDO`
- **WHEN** (CUANDO) se pide su página pública
- **THEN** (ENTONCES) la respuesta es 200 con el contacto y `aceptaReservas` falso

### Requirement: Prestaciones reservables online
`GET /api/public/c/{slug}/prestaciones` SHALL devolver solo las prestaciones activas con `reservable_online` verdadero (RN-RE-02), con id, nombre y duración en minutos, ordenadas por nombre.

#### Scenario: Prestación no reservable oculta
- **GIVEN** (DADO) en A las prestaciones `Consulta` (reservable), `Cirugía` (no reservable) y `Limpieza` (inactiva)
- **WHEN** (CUANDO) se piden las prestaciones de A
- **THEN** (ENTONCES) la respuesta solo incluye `Consulta`

### Requirement: Disponibilidad pública
`GET /api/public/c/{slug}/disponibilidad?prestacion=&desde=&hasta=` SHALL devolver los inicios disponibles según RN-AG-04 y RN-AG-05 para esa prestación, con `desde` y `hasta` como fechas locales inclusivas, cada inicio en ISO-8601 con el desplazamiento del consultorio. Una prestación inexistente, inactiva o no reservable MUST responder 404; un rango inválido o de más de 31 días, 400. Si el consultorio no acepta reservas SHALL devolver una lista vacía.

#### Scenario: Horarios del día
- **GIVEN** (DADO) A atiende el 2026-12-01 de 09:00 a 10:00 local y `Consulta` dura 30 minutos, sin turnos ni bloqueos
- **WHEN** (CUANDO) se pide la disponibilidad de `Consulta` del 2026-12-01 al 2026-12-01
- **THEN** (ENTONCES) la respuesta incluye `2026-12-01T09:00:00-03:00`, `09:15` y `09:30` (mismo día y desplazamiento), y no `09:45`

#### Scenario: Prestación no reservable
- **WHEN** (CUANDO) se pide la disponibilidad de `Cirugía` (no reservable)
- **THEN** (ENTONCES) la respuesta es 404

### Requirement: Reserva online sin cuenta
`POST /api/public/c/{slug}/reservas` SHALL recibir prestación, inicio (ISO-8601 con desplazamiento), nombre, apellido, DNI, email y teléfono, todos obligatorios (RN-RE-01), y crear un turno `RESERVADO` de origen `ONLINE` con su token de gestión y su email `RESERVA_CONFIRMADA`. Un dato faltante o inválido (DNI fuera de RN-PA-02, email mal formado) MUST responder 400 con detalle por campo. Éxito: 201 con id, inicio, fin y prestación, sin el token.

#### Scenario: Reserva de un paciente nuevo
- **GIVEN** (DADO) `09:00` del 2026-12-01 disponible en A y ningún paciente con DNI `30111222`
- **WHEN** (CUANDO) se reserva `Consulta` a esa hora con nombre `Paciente`, apellido `Ficticio`, DNI `30.111.222` y email `paciente.ficticio@example.com`
- **THEN** (ENTONCES) la respuesta es 201, existe un paciente de A con DNI `30111222`, un turno `RESERVADO` `ONLINE` y una notificación `RESERVA_CONFIRMADA` pendiente para ese email

#### Scenario: DNI inválido
- **WHEN** (CUANDO) se reserva con DNI `12AB`
- **THEN** (ENTONCES) la respuesta es 400 con el error en el campo `dni` y no se crea nada

### Requirement: Paciente existente por DNI y apellido
Si el DNI ya existe en el consultorio y el apellido coincide sin distinguir mayúsculas, tildes ni espacios sobrantes, la reserva SHALL usar ese paciente y actualizar su email y teléfono (RN-RE-04). Si el apellido no coincide MUST responder 422 con el contacto del consultorio, sin crear el turno ni modificar el paciente.

#### Scenario: Apellido coincide con otra grafía
- **GIVEN** (DADO) en A el paciente DNI `30111222`, apellido `Gómez`, email `viejo@example.com`
- **WHEN** (CUANDO) reserva con apellido `GOMEZ` y email `nuevo@example.com`
- **THEN** (ENTONCES) la respuesta es 201, el turno es de ese paciente y su email pasa a `nuevo@example.com`

#### Scenario: Apellido que no coincide
- **GIVEN** (DADO) en A el paciente DNI `30111222`, apellido `Gómez`
- **WHEN** (CUANDO) se reserva con ese DNI y apellido `Pérez`
- **THEN** (ENTONCES) la respuesta es 422 con el teléfono y el email del consultorio, no se crea ningún turno y el paciente no cambia

### Requirement: Límite de turnos activos por DNI
Un DNI MUST NOT tener más de 2 turnos futuros activos (`RESERVADO` o `CONFIRMADO`) de origen `ONLINE` en el mismo consultorio (RN-RE-03). La tercera reserva MUST responder 422 sin crear el turno. Los turnos cargados por el consultorio o en otro consultorio no cuentan.

#### Scenario: Tercera reserva rechazada
- **GIVEN** (DADO) el DNI `30111222` con 2 turnos futuros `RESERVADO` online en A
- **WHEN** (CUANDO) reserva un tercero en A
- **THEN** (ENTONCES) la respuesta es 422 y sigue teniendo 2 turnos

#### Scenario: Cancelado libera el cupo
- **GIVEN** (DADO) el DNI `30111222` con 2 turnos online en A, uno de ellos `CANCELADO`
- **WHEN** (CUANDO) reserva otro en A
- **THEN** (ENTONCES) la respuesta es 201

### Requirement: Horario re-verificado al confirmar
Al reservar, el inicio SHALL volver a verificarse contra la disponibilidad vigente (RN-RE-05). Si ya no está disponible, o la base rechaza el solapamiento por una reserva simultánea, MUST responder 409 con hasta 5 inicios alternativos de la misma prestación, desde el día pedido hasta 7 días después, sin crear el turno ni encolar emails.

#### Scenario: Carrera por el mismo horario
- **GIVEN** (DADO) `09:00` del 2026-12-01 disponible en A
- **WHEN** (CUANDO) dos pacientes distintos reservan ese horario a la vez
- **THEN** (ENTONCES) una respuesta es 201 y la otra 409 con alternativas que no incluyen `09:00`, y existe un solo turno activo a esa hora

#### Scenario: Horario fuera de la disponibilidad
- **WHEN** (CUANDO) se reserva a las 03:00 local, fuera del horario de atención
- **THEN** (ENTONCES) la respuesta es 409 con alternativas y no se crea nada

### Requirement: Reservas rechazadas por estado o plan
Si el consultorio no está `ACTIVO` o alcanzó el límite mensual de reservas online de su plan, la reserva MUST responder 409 con el contacto del consultorio, sin crear nada (RN-MT-03, RN-PL-01). El límite del plan `GRATUITO` SHALL ser configurable y contar los turnos `ONLINE` creados en el mes calendario en la zona del consultorio; el plan `PAGO` no tiene límite. La carga manual del consultorio no se ve afectada.

#### Scenario: Consultorio sin verificar
- **GIVEN** (DADO) el consultorio A en `PENDIENTE_VERIFICACION`
- **WHEN** (CUANDO) se reserva un horario
- **THEN** (ENTONCES) la respuesta es 409 con el contacto del consultorio y no se crea ningún turno

#### Scenario: Límite del plan alcanzado
- **GIVEN** (DADO) el límite del plan gratuito configurado en 2 y A `GRATUITO` con 2 turnos online creados este mes
- **WHEN** (CUANDO) se reserva otro
- **THEN** (ENTONCES) la respuesta es 409 y `GET /api/public/c/consultorio-prueba-a` devuelve `aceptaReservas` falso

### Requirement: Límite de tasa en rutas públicas
Las rutas `/api/public/**` MUST limitar los requests por IP (RN-SG-05): las reservas, como máximo 10 por hora; las consultas, 60 por minuto. Ambos valores SHALL ser configurables. Al superarlo SHALL responder 429 en Problem Details sin procesar el pedido. El límite de una IP no afecta a otra.

#### Scenario: Undécima reserva en la hora
- **GIVEN** (DADO) una IP que ya hizo 10 reservas en la última hora
- **WHEN** (CUANDO) envía otra
- **THEN** (ENTONCES) la respuesta es 429 y no se crea ningún turno

#### Scenario: Otra IP no afectada
- **GIVEN** (DADO) una IP limitada
- **WHEN** (CUANDO) otra IP consulta la disponibilidad
- **THEN** (ENTONCES) la respuesta es 200

### Requirement: Sin datos sensibles en respuestas y logs públicos
Las respuestas públicas MUST NOT incluir DNI, datos de otros pacientes, el token de gestión ni datos clínicos (RN-SG-06), y los logs de estas rutas MUST NOT registrar DNI, email ni teléfono (RN-SG-01).

#### Scenario: Respuesta de la reserva
- **WHEN** (CUANDO) una reserva se crea con éxito
- **THEN** (ENTONCES) el cuerpo de la respuesta no contiene el DNI ni el token, y los logs del request no contienen DNI, email ni teléfono
