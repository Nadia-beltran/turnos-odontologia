# clinic-settings-pages Specification

## Purpose

Define las pantallas del panel con las que el consultorio ve y edita sus datos y su link público, sus horarios de atención, sus prestaciones, sus bloqueos y feriados, y sus reglas de reserva y recordatorio, según el rol del usuario.

## Requirements

### Requirement: Sección de configuración por pestañas
La sección `/panel/configuracion` SHALL mostrar las pestañas Datos y link, Horarios, Prestaciones, Bloqueos y Reglas, con Datos y link activa por defecto. La pestaña activa SHALL reflejarse en el fragmento de la URL (`#datos`, `#horarios`, `#prestaciones`, `#bloqueos`, `#reglas`), y abrir la URL con ese fragmento SHALL mostrar esa pestaña.

#### Scenario: Pestaña por defecto
- **WHEN** un `ODONTOLOGO` abre `/panel/configuracion`
- **THEN** se muestra la pestaña Datos y link con `aria-selected="true"`

#### Scenario: Enlace directo a una pestaña
- **WHEN** un `ODONTOLOGO` abre `/panel/configuracion#bloqueos`
- **THEN** se muestra la pestaña Bloqueos

### Requirement: Carga y error al cargar
Cada pestaña SHALL mostrar un estado de carga mientras pide sus datos a la API. Si la carga falla, SHALL mostrar el mensaje del error con un botón "Reintentar" que vuelve a pedir los datos, sin afectar a las otras pestañas.

#### Scenario: Falla de red al cargar prestaciones
- **WHEN** `GET /api/prestaciones` falla por red y el usuario elige "Reintentar" con la red ya disponible
- **THEN** la pestaña muestra primero el error con "Reintentar" y después la tabla de prestaciones

### Requirement: Permisos de edición por rol
El `ODONTOLOGO` SHALL poder editar todas las pestañas. Para `RECEPCION`, Datos y link, Horarios, Prestaciones y Reglas SHALL mostrarse en solo lectura, sin controles de guardar, crear ni desactivar, y Bloqueos SHALL permitir crear y eliminar. Un 403 de la API SHALL mostrarse como mensaje de permiso en la pestaña.

#### Scenario: Recepción en Horarios
- **WHEN** un usuario `RECEPCION` abre la pestaña Horarios
- **THEN** ve las franjas de cada día y no hay botones para agregar, quitar ni guardar

#### Scenario: Recepción en Bloqueos
- **WHEN** un usuario `RECEPCION` abre la pestaña Bloqueos
- **THEN** puede crear un bloqueo y eliminar uno existente

### Requirement: Edición de los datos del consultorio
La pestaña Datos y link SHALL permitir editar nombre, email de contacto, teléfono, dirección y slug, y guardarlos con `PUT /api/consultorio` junto con las reglas vigentes sin cambios. Los errores 400 por campo SHALL mostrarse junto a cada campo, y un 409 SHALL marcar el campo slug con "Ese link ya lo usa otro consultorio.".

#### Scenario: Guardado exitoso
- **WHEN** el odontólogo cambia el nombre y elige "Guardar cambios"
- **THEN** el botón queda deshabilitado durante la request y, al responder 200, la pestaña confirma "Cambios guardados." con los datos devueltos

#### Scenario: Slug ocupado
- **WHEN** el guardado responde 409
- **THEN** el campo slug muestra "Ese link ya lo usa otro consultorio.", tiene `aria-invalid="true"` y recibe el foco

#### Scenario: Slug con formato inválido
- **WHEN** el odontólogo escribe el slug `Mi Consultorio` y guarda
- **THEN** el campo slug muestra un error de formato y no se envía la request

### Requirement: Link público para copiar
La pestaña Datos y link SHALL mostrar el link público `<origen>/c/<slug guardado>` y un botón "Copiar link" que lo copia al portapapeles y confirma "Link copiado.". Si el portapapeles no está disponible, SHALL dejar el link seleccionado para copiarlo a mano. El link MUST reflejar el slug guardado, no el que se está editando.

#### Scenario: Copiar el link
- **WHEN** el slug guardado es `estudio-perez` y el usuario elige "Copiar link"
- **THEN** el portapapeles contiene `<origen>/c/estudio-perez` y se anuncia "Link copiado."

#### Scenario: Slug editado sin guardar
- **WHEN** el odontólogo cambia el slug en el campo y todavía no guardó
- **THEN** el link mostrado sigue usando el slug guardado

### Requirement: Edición del horario semanal
La pestaña Horarios SHALL mostrar los siete días de lunes a domingo con sus franjas. El odontólogo SHALL poder agregar y quitar franjas por día y guardar la semana completa de una vez con `PUT /api/consultorio/horarios`. Un día sin franjas SHALL mostrarse como "Cerrado".

#### Scenario: Agregar una segunda franja
- **WHEN** el odontólogo agrega al lunes la franja 15:00–19:00 junto a 09:00–13:00 y guarda
- **THEN** se envían ambas franjas del lunes con las del resto de la semana y la pestaña confirma "Horario guardado."

#### Scenario: Día sin atención
- **WHEN** el horario no tiene franjas para el domingo
- **THEN** el domingo se muestra como "Cerrado"

### Requirement: Franjas validadas antes de guardar
Antes de enviar el horario, el frontend SHALL marcar las franjas con el fin igual o anterior al inicio y las que se superponen con otra del mismo día, sin enviar la request. Dos franjas contiguas no se superponen. Un 400 de la API SHALL mostrarse como error general de la pestaña.

#### Scenario: Franjas superpuestas
- **WHEN** el martes tiene 09:00–13:00 y 12:00–16:00 y el odontólogo guarda
- **THEN** ambas franjas se marcan con "Se superpone con otra franja del día." y no se envía la request

#### Scenario: Franjas contiguas
- **WHEN** el martes tiene 09:00–13:00 y 13:00–17:00 y el odontólogo guarda
- **THEN** se envía la request

### Requirement: Listado de prestaciones
La pestaña Prestaciones SHALL listar todas las prestaciones del consultorio con nombre, duración en minutos, si se reservan online y si están activas. Las inactivas SHALL distinguirse con la etiqueta "Inactiva".

#### Scenario: Prestación desactivada
- **WHEN** la API devuelve `Control` con `activa` falso
- **THEN** la fila de `Control` muestra la etiqueta "Inactiva"

### Requirement: Alta y edición de prestaciones
El odontólogo SHALL poder crear una prestación y editar una existente con un formulario de nombre, duración y "Se puede reservar online". La duración MUST validarse antes de enviar: de 5 a 480 minutos, en múltiplos de 5. Un nombre repetido (409) SHALL marcarse en el campo nombre.

#### Scenario: Alta válida
- **WHEN** el odontólogo crea `Blanqueamiento` de 90 minutos no reservable online
- **THEN** la API responde 201 y la tabla muestra la prestación nueva

#### Scenario: Duración inválida
- **WHEN** el odontólogo ingresa 32 minutos
- **THEN** el campo duración muestra "Usá un valor de 5 a 480, en múltiplos de 5." y no se envía la request

#### Scenario: Nombre repetido
- **WHEN** el alta responde 409
- **THEN** el campo nombre muestra "Ya tenés una prestación con ese nombre."

### Requirement: Desactivar y reactivar prestaciones
El odontólogo SHALL poder desactivar una prestación activa, previa confirmación que aclara que los turnos ya reservados no cambian, y reactivar una inactiva. Desactivar usa `DELETE /api/prestaciones/{id}` y reactivar usa la edición con `activa` verdadero.

#### Scenario: Desactivar
- **WHEN** el odontólogo desactiva `Control` y confirma
- **THEN** la fila de `Control` pasa a mostrar "Inactiva" y la opción "Reactivar"

### Requirement: Listado de bloqueos
La pestaña Bloqueos SHALL listar los bloqueos con tipo (Feriado, Vacaciones u Otro), inicio, fin y motivo, ordenados por inicio, mostrando fecha y hora en la zona horaria del consultorio. Sin bloqueos SHALL mostrar un estado vacío.

#### Scenario: Feriado
- **WHEN** existe un bloqueo `FERIADO` del 2026-12-25T00:00-03:00 al 2026-12-26T00:00-03:00 con motivo `Navidad`
- **THEN** la lista muestra "Feriado", el 25/12/2026 00:00 y el 26/12/2026 00:00, y "Navidad"

### Requirement: Alta de bloqueo con turnos afectados
El alta SHALL pedir tipo, inicio, fin y motivo opcional (hasta 120 caracteres), y enviar inicio y fin como hora local del consultorio sin desplazamiento. El fin MUST ser posterior al inicio antes de enviar. Si la respuesta trae turnos afectados, SHALL listarlos con fecha, hora, paciente y prestación, y aclarar que no se cancelaron (RN-AG-06).

#### Scenario: Bloqueo sin turnos afectados
- **WHEN** el alta responde 201 con `turnosAfectados` vacío
- **THEN** el bloqueo aparece en la lista y la pestaña confirma "Bloqueo creado."

#### Scenario: Bloqueo con turnos afectados
- **WHEN** el alta responde 201 con dos turnos afectados
- **THEN** la pestaña muestra un aviso con esos dos turnos y el texto "Estos turnos siguen activos: no se cancelaron."

#### Scenario: Fin anterior al inicio
- **WHEN** el usuario ingresa un fin anterior al inicio
- **THEN** el campo fin muestra "El fin tiene que ser posterior al inicio." y no se envía la request

### Requirement: Eliminación de bloqueo
El usuario SHALL poder eliminar un bloqueo, previa confirmación. Al responder 204, el bloqueo SHALL desaparecer de la lista.

#### Scenario: Eliminar
- **WHEN** el usuario elimina el bloqueo de Navidad y confirma
- **THEN** se envía `DELETE /api/bloqueos/{id}` y el bloqueo ya no se lista

### Requirement: Edición de reglas de reserva y recordatorio
La pestaña Reglas SHALL permitir editar la anticipación mínima (0 a 10080 minutos), el horizonte de reserva (1 a 365 días) y las horas del recordatorio (25 a 168), validando esos rangos antes de enviar, y guardarlas con `PUT /api/consultorio` junto con los datos vigentes. La pestaña SHALL explicar que el recordatorio sale al menos 25 h antes para que el paciente pueda cancelar.

#### Scenario: Recordatorio de 24 horas
- **WHEN** el odontólogo ingresa 24 horas de recordatorio y guarda
- **THEN** el campo muestra "Usá un valor de 25 a 168 horas." y no se envía la request

#### Scenario: Recordatorio de 25 horas
- **WHEN** el odontólogo ingresa 25 horas y guarda
- **THEN** la API responde 200 y la pestaña confirma "Reglas guardadas."
