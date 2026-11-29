# waitlist Specification

## Purpose

Lista de espera de un consultorio: inscripción y baja de pacientes sin cuenta, oferta automática de cada horario liberado, aceptación del primero que responde sin doble turno, y vencimiento periódico de ofertas e inscripciones.

## Requirements

### Requirement: Inscripción pública en la lista de espera
El sistema SHALL permitir que un paciente sin cuenta se inscriba en la lista de espera de un consultorio identificado solo por su slug, con nombre, apellido, DNI, email, teléfono, `fechaDesde`, `fechaHasta` y una prestación opcional (RN-LE-01, RN-MT-02). La inscripción nace `ACTIVA`, encola un email `INSCRIPCION_ESPERA` con el rango y un link de baja (RN-LE-08) y queda auditada. La respuesta MUST NOT incluir DNI, tokens ni identificadores del consultorio.

#### Scenario: Inscripción válida
- **GIVEN** (DADO) un consultorio `ACTIVO` con slug `consultorio-ficticio`, horizonte de 60 días y hoy 2026-12-01 en su zona
- **WHEN** (CUANDO) un paciente ficticio con DNI `30111222` se inscribe del 2026-12-02 al 2026-12-20 sin prestación
- **THEN** (ENTONCES) la API responde 201 con el id de la inscripción, el rango y prestación nula, la inscripción queda `ACTIVA`, se encola un `INSCRIPCION_ESPERA` con link de baja y se audita `INSCRIPCION_ESPERA_CREADA`

#### Scenario: Ya tiene una inscripción activa
- **GIVEN** (DADO) el paciente ficticio con DNI `30111222` ya tiene una inscripción `ACTIVA` en el consultorio
- **WHEN** (CUANDO) se inscribe de nuevo
- **THEN** (ENTONCES) la API responde 409 con `type` `/problems/inscripcion-activa` y no se crea otra inscripción ni se encola email

#### Scenario: Dos inscripciones simultáneas del mismo paciente
- **WHEN** (CUANDO) llegan a la vez dos inscripciones válidas del mismo DNI en el mismo consultorio
- **THEN** (ENTONCES) exactamente una responde 201 y la otra 409 `/problems/inscripcion-activa`

### Requirement: Límite de tasa en la inscripción pública
La inscripción pública SHALL tener un límite de pedidos por IP, con capacidad y ventana configurables en `application.yml` (`app.public.limite-tasa.inscripciones`, por defecto 10 por hora, RN-SG-05), con un cupo propio que no comparte con las reservas ni con las consultas. El pedido que supera el cupo MUST responder 429 antes de procesarse, sin crear inscripción, paciente ni email. Se reutiliza el limitador de C-06 sin cambiar su comportamiento.

#### Scenario: Pedido que supera el cupo
- **GIVEN** (DADO) un cupo de 2 inscripciones por IP en la ventana
- **WHEN** (CUANDO) la misma IP envía una tercera inscripción
- **THEN** (ENTONCES) la API responde 429, no se crea ninguna inscripción ni se encola email, y otra IP sigue pudiendo inscribirse

#### Scenario: Cupo separado de reservas y consultas
- **GIVEN** (DADO) una IP que agotó el cupo de inscripciones
- **WHEN** (CUANDO) esa IP reserva online o consulta una oferta
- **THEN** (ENTONCES) esos pedidos no se ven afectados por el cupo de inscripciones

### Requirement: Rango y prestación válidos en la inscripción
El rango MUST cumplir `fechaDesde <= fechaHasta`, `fechaDesde` no anterior a hoy y `fechaHasta` no posterior a hoy más `horizonte_reserva_dias`, en la zona horaria del consultorio (RN-LE-01). La prestación, si viene, MUST estar activa y ser reservable online en ese consultorio.

#### Scenario: Rango fuera del horizonte
- **GIVEN** (DADO) horizonte de 60 días y hoy 2026-12-01
- **WHEN** (CUANDO) se inscribe con `fechaHasta` 2027-02-15
- **THEN** (ENTONCES) la API responde 400 con el error en el campo `fechaHasta` y no se crea nada

#### Scenario: Rango invertido o en el pasado
- **WHEN** (CUANDO) se inscribe con `fechaDesde` posterior a `fechaHasta`, o con `fechaDesde` anterior a hoy
- **THEN** (ENTONCES) la API responde 400 y no se crea nada

#### Scenario: Prestación no reservable
- **WHEN** (CUANDO) se inscribe con una prestación inactiva, no reservable online o de otro consultorio
- **THEN** (ENTONCES) la API responde 404 y no se crea nada

### Requirement: Paciente de la inscripción
El paciente SHALL resolverse por DNI y apellido con la misma regla de la reserva online (RN-RE-04).

#### Scenario: DNI existente con el mismo apellido
- **GIVEN** (DADO) un paciente con DNI `30111222` y apellido `Ficticio`
- **WHEN** (CUANDO) se inscribe con ese DNI, apellido `ficticio` y un email nuevo
- **THEN** (ENTONCES) la API responde 201, la inscripción es de ese paciente y su email queda actualizado

#### Scenario: DNI existente con otro apellido
- **GIVEN** (DADO) un paciente con DNI `30111222` y apellido `Ficticio`
- **WHEN** (CUANDO) alguien se inscribe con ese DNI y apellido `Otro`
- **THEN** (ENTONCES) la API responde 422 con `type` `/problems/contactar-consultorio` y el contacto del consultorio, y el paciente no cambia

### Requirement: Una inscripción activa por paciente y consultorio
La base de datos MUST impedir que un paciente tenga más de una inscripción `ACTIVA` en el mismo consultorio. Las inscripciones `ASIGNADA`, `CANCELADA` o `VENCIDA` MUST NOT impedir una inscripción nueva.

#### Scenario: Reinscripción después de una baja
- **GIVEN** (DADO) un paciente con una inscripción `CANCELADA`
- **WHEN** (CUANDO) se inscribe otra vez
- **THEN** (ENTONCES) la API responde 201 y el paciente queda con una inscripción `ACTIVA` y otra `CANCELADA`

### Requirement: Baja de la lista desde el email
El sistema SHALL permitir darse de baja sin sesión con el token del link de baja del email de inscripción o con el token de cualquier email de oferta dirigido a esa inscripción (RN-LE-08, US-052). La baja pasa la inscripción de `ACTIVA` a `CANCELADA` y queda auditada. Pedir la baja de una inscripción que ya no está `ACTIVA` responde 204 sin cambios. Un token inexistente MUST responder 404 sin revelar si existe otra inscripción.

#### Scenario: Baja con el link de la inscripción
- **GIVEN** (DADO) una inscripción `ACTIVA` y el token de baja de su email
- **WHEN** (CUANDO) se pide la baja con ese token
- **THEN** (ENTONCES) la API responde 204, la inscripción queda `CANCELADA` y se audita `INSCRIPCION_ESPERA_CANCELADA`

#### Scenario: Baja con el link de una oferta
- **GIVEN** (DADO) una inscripción `ACTIVA` que recibió una oferta
- **WHEN** (CUANDO) se pide la baja con el token de esa oferta
- **THEN** (ENTONCES) la API responde 204 y la inscripción queda `CANCELADA`

#### Scenario: Baja repetida
- **GIVEN** (DADO) una inscripción ya `CANCELADA`
- **WHEN** (CUANDO) se pide la baja otra vez con el mismo token
- **THEN** (ENTONCES) la API responde 204 y no se audita de nuevo

#### Scenario: Baja de una inscripción asignada o vencida
- **GIVEN** (DADO) una inscripción `ASIGNADA` o `VENCIDA`
- **WHEN** (CUANDO) se pide la baja con su token
- **THEN** (ENTONCES) la API responde 204 y la inscripción conserva su estado

#### Scenario: Token desconocido
- **WHEN** (CUANDO) se pide la baja con un token que no existe
- **THEN** (ENTONCES) la API responde 404

### Requirement: Oferta al liberarse un turno
Cuando un turno que no es sobreturno pasa a `CANCELADO` o `REPROGRAMADO` y la transacción se confirma, el sistema SHALL crear una oferta `ABIERTA` con el sillón, inicio, fin y prestación del turno, si su inicio es posterior a ahora más `anticipacion_minima_reserva_min` (RN-TU-06, RN-LE-02). Vence en el inicio menos esa anticipación (RN-LE-05). Un turno liberado MUST generar como máximo una oferta, creada en una transacción propia que no revierte la liberación si falla. Se audita `OFERTA_CREADA`.

#### Scenario: Cancelación con anticipación suficiente
- **GIVEN** (DADO) anticipación mínima de 60 minutos, ahora 2026-12-01T12:00Z y un turno de 2026-12-03T13:00Z a 13:30Z
- **WHEN** (CUANDO) el consultorio lo cancela y la transacción se confirma
- **THEN** (ENTONCES) existe una oferta `ABIERTA` de 13:00Z a 13:30Z que vence 2026-12-03T12:00Z

#### Scenario: Liberación demasiado cercana
- **GIVEN** (DADO) anticipación mínima de 60 minutos y un turno que empieza en 30 minutos
- **WHEN** (CUANDO) se cancela
- **THEN** (ENTONCES) no se crea ninguna oferta

#### Scenario: Cancelación revertida
- **WHEN** (CUANDO) la transacción de una cancelación se revierte
- **THEN** (ENTONCES) no se crea ninguna oferta

#### Scenario: Aviso repetido
- **GIVEN** (DADO) un turno liberado que ya tiene oferta
- **WHEN** (CUANDO) se procesa otra vez su aviso de liberación
- **THEN** (ENTONCES) sigue existiendo una sola oferta y no se encolan emails nuevos

#### Scenario: Sobreturno liberado
- **WHEN** (CUANDO) se cancela un sobreturno
- **THEN** (ENTONCES) no se crea ninguna oferta

### Requirement: Destinatarios compatibles de la oferta
El sistema SHALL enviar la oferta a las inscripciones `ACTIVA` del consultorio que cumplan RN-LE-02: el día local del inicio está en su rango, su prestación (o la liberada si no eligió) dura como máximo lo que el horario, y el paciente no es el del turno liberado. Una prestación elegida MUST seguir activa y reservable online. Como máximo 20 inscripciones, las más antiguas primero (SU-14). Sin destinatarios, la oferta queda `EXPIRADA` en el acto y el horario sigue disponible online.

#### Scenario: Envío a inscriptos compatibles
- **GIVEN** (DADO) un horario liberado de 30 minutos el 2026-12-03 y tres inscripciones `ACTIVA`: A (2026-12-01 a 2026-12-10, sin prestación), B (2026-12-01 a 2026-12-10, prestación de 30 minutos) y C (2026-12-05 a 2026-12-10)
- **WHEN** (CUANDO) se crea la oferta
- **THEN** (ENTONCES) A y B reciben un envío con token propio y un `OFERTA_HUECO` cada uno, y C no recibe nada

#### Scenario: Prestación que no entra en el horario
- **GIVEN** (DADO) un horario liberado de 30 minutos y una inscripción con una prestación de 60 minutos
- **WHEN** (CUANDO) se crea la oferta
- **THEN** (ENTONCES) esa inscripción no recibe envío

#### Scenario: Paciente que liberó el turno
- **GIVEN** (DADO) el paciente del turno cancelado tiene una inscripción `ACTIVA` compatible
- **WHEN** (CUANDO) se crea la oferta
- **THEN** (ENTONCES) esa inscripción no recibe envío

#### Scenario: Tope de 20 destinatarios
- **GIVEN** (DADO) 25 inscripciones compatibles
- **WHEN** (CUANDO) se crea la oferta
- **THEN** (ENTONCES) se crean exactamente 20 envíos, para las 20 inscripciones más antiguas

#### Scenario: Sin inscriptos compatibles
- **WHEN** (CUANDO) se crea una oferta y ninguna inscripción es compatible
- **THEN** (ENTONCES) la oferta queda `EXPIRADA`, no se encola ningún email y la disponibilidad online incluye ese horario

#### Scenario: Inscripciones de otro consultorio
- **GIVEN** (DADO) una inscripción compatible en otro consultorio
- **WHEN** (CUANDO) se crea la oferta
- **THEN** (ENTONCES) esa inscripción no recibe envío

### Requirement: Email de oferta por destinatario
Por cada destinatario SHALL crearse un envío con un token propio de al menos 128 bits, guardado solo como hash SHA-256 (SU-04, RN-SG-01), y encolarse un `OFERTA_HUECO` con fecha y hora en la zona del consultorio, la prestación que se asignaría, el link de la oferta y el link de baja, sin datos clínicos ni DNI (RN-SG-06, RN-LE-08).

#### Scenario: Contenido del email de oferta
- **GIVEN** (DADO) un consultorio en `America/Argentina/Buenos_Aires` y una oferta que empieza 2026-12-03T13:00Z
- **WHEN** (CUANDO) se encola el `OFERTA_HUECO` de un destinatario
- **THEN** (ENTONCES) el email muestra 10:00, lleva un link de oferta que resuelve a ese envío y un link de baja, y no contiene DNI

#### Scenario: Tokens distintos por destinatario
- **WHEN** (CUANDO) una oferta se envía a dos inscripciones
- **THEN** (ENTONCES) cada envío tiene un token distinto y la base guarda solo sus hashes

### Requirement: Horario ofertado sigue reservable
Mientras una oferta está `ABIERTA`, su horario SHALL seguir disponible para la reserva online y la carga manual; gana el primero que lo ocupa por cualquier canal (SU-05).

#### Scenario: Reserva online durante una oferta abierta
- **GIVEN** (DADO) una oferta `ABIERTA` de 13:00Z a 13:30Z
- **WHEN** (CUANDO) un paciente reserva online ese horario
- **THEN** (ENTONCES) la reserva responde 201

### Requirement: Consulta pública de una oferta
`GET` de una oferta por su token SHALL devolver, sin sesión, el estado, la fecha y hora de inicio y fin en la zona del consultorio, la prestación que se asignaría (RN-LE-06) y los datos públicos del consultorio, sin DNI, datos clínicos ni datos de otros destinatarios (RN-SG-06). Un token inexistente MUST responder 404.

#### Scenario: Oferta abierta
- **GIVEN** (DADO) una oferta `ABIERTA` vigente y el token de un envío
- **WHEN** (CUANDO) se consulta con ese token
- **THEN** (ENTONCES) la API responde 200 con estado `ABIERTA`, inicio, fin, prestación y consultorio

#### Scenario: Oferta ya tomada
- **GIVEN** (DADO) una oferta `TOMADA`
- **WHEN** (CUANDO) otro destinatario la consulta con su token
- **THEN** (ENTONCES) la API responde 200 con estado `TOMADA`

#### Scenario: Token desconocido
- **WHEN** (CUANDO) se consulta con un token que no existe
- **THEN** (ENTONCES) la API responde 404

### Requirement: Aceptación de una oferta
Aceptar una oferta `ABIERTA` vigente SHALL, en una única transacción, crear un turno `LISTA_ESPERA` `CONFIRMADO` para el paciente, con la prestación de la inscripción (o la liberada) y el inicio del horario (RN-LE-03, RN-LE-06), por el mismo camino que todo turno para que la exclusión impida un doble turno; pasar la oferta a `TOMADA` y la inscripción a `ASIGNADA` (RN-LE-04); encolar `RESERVA_CONFIRMADA` con link de gestión; y auditar `OFERTA_TOMADA`. Responde 200 con el turno, sin token ni DNI.

#### Scenario: Primer paciente que acepta
- **GIVEN** (DADO) una oferta `ABIERTA` vigente enviada a A y B, ambas inscripciones `ACTIVA`
- **WHEN** (CUANDO) A acepta
- **THEN** (ENTONCES) la API responde 200 con el turno, el turno es `LISTA_ESPERA` y `CONFIRMADO`, la oferta queda `TOMADA` con ese turno, la inscripción de A queda `ASIGNADA`, la de B sigue `ACTIVA`, se encola un `RESERVA_CONFIRMADA` para A y se audita `OFERTA_TOMADA`

#### Scenario: Oferta ya tomada
- **GIVEN** (DADO) una oferta `TOMADA` por A
- **WHEN** (CUANDO) B acepta
- **THEN** (ENTONCES) la API responde 409 con `type` `/problems/oferta-tomada` y no se crea ningún turno

#### Scenario: Oferta expirada
- **GIVEN** (DADO) una oferta `EXPIRADA`, o `ABIERTA` con vencimiento en el pasado
- **WHEN** (CUANDO) un destinatario acepta
- **THEN** (ENTONCES) la API responde 410 con `type` `/problems/oferta-expirada` y no se crea ningún turno

#### Scenario: Inscripción dada de baja después del envío
- **GIVEN** (DADO) una oferta `ABIERTA` vigente y la inscripción del destinatario `CANCELADA` o `VENCIDA`
- **WHEN** (CUANDO) ese destinatario acepta
- **THEN** (ENTONCES) la API responde 410 con `type` `/problems/oferta-expirada` y no se crea ningún turno

#### Scenario: Horario ocupado por otro canal
- **GIVEN** (DADO) una oferta `ABIERTA` cuyo horario ya ocupó una reserva online
- **WHEN** (CUANDO) un destinatario acepta
- **THEN** (ENTONCES) la API responde 409 con `type` `/problems/oferta-tomada`, no se crea ningún turno, la oferta queda `ANULADA` y se audita `OFERTA_ANULADA`

#### Scenario: Prestación de la inscripción usada
- **GIVEN** (DADO) un horario liberado de 60 minutos con prestación X y una inscripción con prestación Y de 30 minutos
- **WHEN** (CUANDO) esa inscripción acepta
- **THEN** (ENTONCES) el turno tiene prestación Y, empieza en el inicio del horario liberado y dura 30 minutos

#### Scenario: Token desconocido
- **WHEN** (CUANDO) se acepta con un token que no existe
- **THEN** (ENTONCES) la API responde 404

### Requirement: Aceptaciones concurrentes
Si dos destinatarios aceptan la misma oferta a la vez, exactamente uno SHALL obtener el turno y el otro MUST recibir 409 `/problems/oferta-tomada`. La oferta MUST quedar `TOMADA` por el ganador, nunca `ANULADA`, y MUST existir un solo turno activo en ese horario.

#### Scenario: Dos aceptaciones simultáneas
- **GIVEN** (DADO) una oferta `ABIERTA` vigente enviada a A y B
- **WHEN** (CUANDO) A y B aceptan al mismo tiempo desde dos hilos
- **THEN** (ENTONCES) una respuesta es 200 y la otra 409, hay un solo turno `LISTA_ESPERA` en ese horario y la oferta está `TOMADA` con ese turno

### Requirement: Vencimiento periódico de ofertas e inscripciones
En cada ejecución periódica (tick), el sistema SHALL pasar a `EXPIRADA` las ofertas `ABIERTA` cuyo vencimiento ya pasó (RN-LE-05) y a `VENCIDA` las inscripciones `ACTIVA` cuyo `fecha_hasta` es anterior a la fecha actual en la zona horaria de su consultorio (RN-LE-07), en todos los consultorios. Repetir la ejecución MUST NOT cambiar nada más. Las ofertas `TOMADA` o `ANULADA` y las inscripciones `ASIGNADA` o `CANCELADA` MUST NOT cambiar.

#### Scenario: Oferta vencida
- **GIVEN** (DADO) una oferta `ABIERTA` con vencimiento 2026-12-03T12:00Z y ahora 2026-12-03T12:05Z
- **WHEN** (CUANDO) corre el tick
- **THEN** (ENTONCES) la oferta queda `EXPIRADA`

#### Scenario: Oferta todavía vigente o tomada
- **GIVEN** (DADO) una oferta `ABIERTA` que vence mañana y otra `TOMADA` ya vencida
- **WHEN** (CUANDO) corre el tick
- **THEN** (ENTONCES) ninguna cambia de estado

#### Scenario: Inscripción vencida según la zona del consultorio
- **GIVEN** (DADO) un consultorio en `America/Argentina/Buenos_Aires`, una inscripción `ACTIVA` con `fecha_hasta` 2026-12-01 y ahora 2026-12-02T02:00Z (todavía 2026-12-01 en esa zona)
- **WHEN** (CUANDO) corre el tick
- **THEN** (ENTONCES) la inscripción sigue `ACTIVA`, y pasa a `VENCIDA` en el primer tick a partir de 2026-12-02T03:00Z

#### Scenario: Tick repetido
- **WHEN** (CUANDO) el tick corre dos veces seguidas
- **THEN** (ENTONCES) la segunda ejecución no cambia ningún estado

### Requirement: Lista de espera en el panel
`ODONTOLOGO` y `RECEPCION` SHALL poder ver, solo de su consultorio, las inscripciones `ACTIVA` (paciente por nombre y apellido, prestación, rango y fecha de inscripción, de la más antigua a la más nueva) y las ofertas cuyo inicio es desde hoy en adelante en la zona del consultorio, por inicio, con su estado, horario, prestación y cantidad de envíos (US-053). La respuesta MUST NOT incluir DNI ni tokens. Sin sesión MUST responder 401 y con otro rol 403.

#### Scenario: Listado del consultorio
- **GIVEN** (DADO) dos inscripciones `ACTIVA`, una `CANCELADA` y una oferta `TOMADA` para mañana en el consultorio A, y una inscripción `ACTIVA` en el consultorio B
- **WHEN** (CUANDO) `RECEPCION` de A consulta la lista
- **THEN** (ENTONCES) recibe las dos inscripciones activas de A y la oferta con estado `TOMADA`, y nada de B

#### Scenario: Sin sesión
- **WHEN** (CUANDO) se consulta la lista sin sesión
- **THEN** (ENTONCES) la API responde 401

### Requirement: Baja de una inscripción desde el panel
`ODONTOLOGO` y `RECEPCION` SHALL poder dar de baja una inscripción `ACTIVA` de su consultorio, que pasa a `CANCELADA` y queda auditada. Dar de baja una inscripción ya `CANCELADA` MUST responder 204 sin cambios. Una inscripción `ASIGNADA` o `VENCIDA` MUST responder 409. Una inscripción de otro consultorio o inexistente MUST responder 404.

#### Scenario: Baja de una inscripción activa
- **GIVEN** (DADO) una inscripción `ACTIVA` del consultorio de la sesión
- **WHEN** (CUANDO) `ODONTOLOGO` la da de baja
- **THEN** (ENTONCES) la API responde 204, la inscripción queda `CANCELADA` y se audita `INSCRIPCION_ESPERA_CANCELADA`

#### Scenario: Inscripción asignada
- **GIVEN** (DADO) una inscripción `ASIGNADA`
- **WHEN** (CUANDO) se la da de baja desde el panel
- **THEN** (ENTONCES) la API responde 409 y la inscripción sigue `ASIGNADA`

#### Scenario: Inscripción de otro consultorio
- **WHEN** (CUANDO) se da de baja el id de una inscripción de otro consultorio
- **THEN** (ENTONCES) la API responde 404 y esa inscripción no cambia

### Requirement: Datos de lista de espera aislados por consultorio
Inscripciones, ofertas y envíos SHALL pertenecer a un consultorio y MUST NOT leerse, crearse ni modificarse desde otro (RN-MT-01). Sin contexto de consultorio, las operaciones MUST fallar.

#### Scenario: Lectura de otro consultorio
- **GIVEN** (DADO) una inscripción, una oferta y un envío del consultorio A
- **WHEN** (CUANDO) se buscan por id con el contexto del consultorio B
- **THEN** (ENTONCES) no se encuentran

#### Scenario: Escritura en otro consultorio
- **WHEN** (CUANDO) con el contexto de B se intenta crear o modificar un dato de lista de espera de A
- **THEN** (ENTONCES) la operación falla y el dato no cambia

### Requirement: Sin datos de pacientes en tokens, URLs y logs
Los tokens de baja y de oferta MUST guardarse solo como hash SHA-256 (RN-SG-01). Los logs de la lista de espera MUST registrar solo identificadores: nunca nombre, apellido, DNI, email, teléfono ni tokens en claro (RN-SG-06). Los links de los emails MUST apuntar al frontend y llevar solo el token.

#### Scenario: Inscripción y oferta sin datos en logs
- **WHEN** (CUANDO) un paciente ficticio se inscribe, recibe una oferta y la acepta
- **THEN** (ENTONCES) los logs capturados no contienen su nombre, apellido, DNI, email, teléfono ni los tokens en claro, y la base guarda los tokens solo como hash de 64 caracteres
