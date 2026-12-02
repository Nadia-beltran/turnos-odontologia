# waitlist-pages Specification

## Purpose

Define las páginas con las que el paciente se anota en la lista de espera, toma un turno liberado o sale de la lista, y la sección del panel con la que el consultorio ve inscriptos y ofertas.

## Requirements

### Requirement: Inscripción pública
`/c/:slug/lista-espera` SHALL pedir rango de fechas (desde hoy en la zona del consultorio), prestación opcional y datos personales, y SHALL enviar `POST /api/public/c/{slug}/lista-espera`. MUST NOT enviar con campos vacíos, un email sin @ o `hasta` anterior a `desde`. Un 409 de inscripción activa SHALL informarse como aviso, un 422 SHALL mostrar el contacto del consultorio y los errores por campo SHALL marcarse en su campo.

#### Scenario: Inscripción sin prestación
- **WHEN** el paciente completa sus datos y deja "Cualquiera"
- **THEN** se envía `prestacionId: null` y se muestra "Ya estás en la lista de espera" con "Cualquier prestación"

### Requirement: Oferta
`/o/:token` SHALL mostrar fecha, hora y prestación de una oferta abierta, con "Quiero este turno". Aceptarla SHALL mostrar el turno confirmado. Un 409 `/problems/oferta-tomada` SHALL mostrar "Este turno ya fue tomado", un 410 "Esta oferta expiró" y un 404 "Este link no es válido". Una oferta que no está abierta MUST NOT ofrecer "Quiero este turno".

#### Scenario: Otro la tomó antes
- **WHEN** se elige "Quiero este turno" y la API responde 409 `/problems/oferta-tomada`
- **THEN** se muestra "Este turno ya fue tomado", el contacto del consultorio y "Salir de la lista de espera"

### Requirement: Baja
`/lista-espera/baja/:token` MUST NOT dar de baja al abrirse; SHALL hacerlo solo al elegir "Salir de la lista de espera".

#### Scenario: Confirmación
- **WHEN** se abre el link y después se elige el botón
- **THEN** recién ahí se envía `POST /api/public/lista-espera/baja/{token}` y se muestra "Listo, saliste de la lista"

### Requirement: Panel de lista de espera
`/panel/lista-espera` SHALL listar las inscripciones activas en orden de inscripción, con su paciente, prestación y fechas, y permitir darlas de baja con confirmación. SHALL listar las ofertas desde hoy con horario en la zona del consultorio, prestación, avisados y estado.

#### Scenario: Baja desde el panel
- **WHEN** se confirma "Dar de baja" de una inscripción
- **THEN** se envía `DELETE /api/lista-espera/{id}`, se avisa "Inscripción dada de baja." y se vuelve a leer la lista

### Requirement: Ofertas en la agenda
La agenda SHALL mostrar cada oferta `ABIERTA` en su horario como "Liberado · ofrecido", con prestación y cantidad de avisados. Si la lista de espera no responde, la agenda SHALL cargar igual.

#### Scenario: Horario ofrecido
- **GIVEN** una oferta abierta a las 16:00 avisada a 3 personas
- **WHEN** se abre ese día en la agenda
- **THEN** se ve "Liberado · ofrecido" con "16:00 · Consulta · avisado a 3"
