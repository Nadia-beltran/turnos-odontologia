# panel-shell Specification

## Purpose

Define la estructura común del panel del consultorio: quién puede verlo, cómo se navega entre secciones según el rol, cómo se cierra la sesión y qué pasa cuando la sesión vence o falta permiso.

## Requirements

### Requirement: Guard de sesión del panel
Al abrir cualquier ruta que empiece con `/panel`, el frontend SHALL consultar el usuario actual a la API, mostrando un estado de carga, antes de mostrar el contenido. Sin sesión SHALL navegar a `/login?volver=<ruta actual>` sin agregar una entrada al historial.

#### Scenario: Sin sesión
- **WHEN** un visitante sin sesión abre `/panel/pacientes`
- **THEN** el frontend navega a `/login?volver=%2Fpanel%2Fpacientes` y el botón atrás no vuelve a `/panel/pacientes`

#### Scenario: Con sesión
- **WHEN** un `ODONTOLOGO` con sesión válida abre `/panel/pacientes`
- **THEN** se muestra el shell del panel con la sección Pacientes activa

### Requirement: Entrada al panel
La ruta `/panel` SHALL llevar a `/panel/agenda` sin agregar una entrada al historial.

#### Scenario: Abrir el panel
- **WHEN** un usuario con sesión abre `/panel`
- **THEN** la URL queda en `/panel/agenda` y se muestra la sección Agenda

### Requirement: Navegación por rol
El shell SHALL mostrar las secciones Agenda, Pacientes, Lista de espera, Reportes y Configuración para `ODONTOLOGO`, y todas menos Reportes para `RECEPCION`. La sección actual SHALL marcarse con `aria-current="page"`. Una sección no permitida al rol SHALL mostrar un aviso de permiso denegado.

#### Scenario: Recepción
- **WHEN** un usuario `RECEPCION` abre el panel
- **THEN** la navegación no incluye Reportes

#### Scenario: Recepción en una ruta no permitida
- **WHEN** un usuario `RECEPCION` abre `/panel/reportes`
- **THEN** se muestra el aviso "No tenés permiso para ver esta sección" dentro del shell

### Requirement: Secciones aún no disponibles
Mientras una sección no tenga su pantalla, el shell SHALL mostrar en ella un estado vacío que diga que la sección estará disponible pronto, sin errores.

#### Scenario: Sección pendiente
- **WHEN** un `ODONTOLOGO` abre `/panel/lista-espera` antes de que exista su pantalla
- **THEN** el contenido muestra el estado "Disponible pronto" con el título de la sección

### Requirement: Usuario actual y consultorio
El shell SHALL mostrar el nombre del usuario, su rol en español y el nombre del consultorio, leídos de la respuesta del usuario actual.

#### Scenario: Datos visibles
- **WHEN** la API devuelve el usuario "Ana Pérez", rol `ODONTOLOGO` y consultorio "Estudio Pérez"
- **THEN** el shell muestra "Ana Pérez", "Odontóloga/o" y "Estudio Pérez"

### Requirement: Cierre de sesión
El shell SHALL ofrecer "Cerrar sesión". Al usarlo SHALL cerrar la sesión en la API y navegar a `/login`. Si la API falla, SHALL navegar igual a `/login`.

#### Scenario: Logout
- **WHEN** el usuario elige "Cerrar sesión"
- **THEN** se cierra la sesión en la API y se muestra `/login`; abrir luego `/panel` redirige al login

### Requirement: Aviso de email sin verificar
Si el usuario actual tiene el email sin verificar, el shell SHALL mostrar un aviso persistente que explica que la página pública no acepta reservas hasta verificarlo. Para `ODONTOLOGO` el aviso SHALL incluir "Reenviar link", que pide el reenvío a la API e informa el resultado.

#### Scenario: Reenvío del link
- **WHEN** un `ODONTOLOGO` sin verificar elige "Reenviar link"
- **THEN** el botón queda deshabilitado durante la request y el aviso confirma "Te enviamos un link nuevo."

#### Scenario: Email ya verificado mientras tanto
- **WHEN** el reenvío responde 409
- **THEN** el aviso desaparece y el shell vuelve a consultar el usuario actual

### Requirement: Sesión vencida durante el uso
Cuando una request a la API fuera de `/api/auth/` responda 401, el frontend SHALL navegar a `/login?volver=<ruta actual>` y la página de login SHALL indicar que la sesión venció.

#### Scenario: Vencimiento por inactividad
- **WHEN** la sesión venció y una pantalla del panel pide datos a la API
- **THEN** el frontend navega a `/login?volver=<ruta>` y muestra "Tu sesión venció. Ingresá de nuevo."

### Requirement: Permiso denegado sin cerrar la sesión
Una respuesta 403 de la API SHALL informarse a la pantalla que hizo la request como un error con un mensaje de permiso, y MUST NOT cerrar la sesión ni navegar fuera de la pantalla.

#### Scenario: Acción no permitida
- **WHEN** una acción del panel recibe 403
- **THEN** la pantalla sigue visible, muestra el mensaje de permiso y la sesión sigue abierta

### Requirement: Cuenta sin consultorio
Si el usuario actual es `ADMIN_SAAS`, el panel del consultorio SHALL llevarlo a `/admin`, reemplazando la entrada del historial, en lugar de mostrar el shell del consultorio.

#### Scenario: Administrador SaaS
- **WHEN** un `ADMIN_SAAS` inicia sesión y llega a `/panel`
- **THEN** termina en `/admin` y no se muestra la navegación del consultorio

#### Scenario: Administrador SaaS en una sección del consultorio
- **GIVEN** (DADO) una sesión del `ADMIN_SAAS`
- **WHEN** (CUANDO) abre `/panel/agenda`
- **THEN** (ENTONCES) termina en `/admin` sin que se pida ninguna API del consultorio

### Requirement: Shell adaptable
En pantallas de 1024 px o más, la navegación SHALL ser una barra lateral siempre visible. En pantallas más angostas SHALL plegarse detrás de un botón "Menú" con `aria-expanded`, que se cierra al elegir una sección o con Escape.

#### Scenario: Celular
- **WHEN** el panel se abre a 390 px de ancho y el usuario toca "Menú" y luego "Pacientes"
- **THEN** se muestra la sección Pacientes y la navegación vuelve a plegarse
