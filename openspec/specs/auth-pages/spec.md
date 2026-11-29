# auth-pages Specification

## Purpose

Define las pantallas públicas con las que un odontólogo registra su consultorio, inicia sesión, verifica su email y recupera su contraseña, y cómo informan carga, éxito y error.

## Requirements

### Requirement: Registro del consultorio
La página `/registro` SHALL pedir nombre del consultorio, nombre del odontólogo, email y contraseña (mínimo 10 caracteres), enviarlos al registro de la API y, ante una respuesta exitosa, mostrar un mensaje que pide revisar el email, con un enlace a `/login`. El mensaje MUST ser el mismo aunque el email ya estuviera registrado.

#### Scenario: Registro aceptado
- **WHEN** el usuario completa los cuatro campos válidos y envía el formulario
- **THEN** la página reemplaza el formulario por un mensaje que pide revisar el email y un enlace a `/login`

#### Scenario: Contraseña corta
- **WHEN** el usuario envía una contraseña de 9 caracteres
- **THEN** el formulario no se envía y el campo contraseña muestra el error "Usá al menos 10 caracteres"

### Requirement: Errores por campo del servidor
Cuando la API rechace un formulario de autenticación con 400 y `errors` por campo, la página SHALL mostrar cada mensaje junto a su campo, marcarlo como inválido para tecnologías de asistencia y llevar el foco al primer campo con error. Los valores cargados MUST conservarse, salvo las contraseñas.

#### Scenario: Email con formato inválido según el servidor
- **WHEN** el registro responde 400 con un error en el campo `email`
- **THEN** el campo email muestra ese mensaje, tiene `aria-invalid="true"` y recibe el foco

### Requirement: Error general y envío en curso
Mientras una request de una página de autenticación esté en curso, su botón principal SHALL quedar deshabilitado e indicar la carga. Ante un error que no es por campo, como 401, 429, 5xx o falla de red, la página SHALL mostrar el `detail` recibido en una alerta y volver a habilitar el formulario.

#### Scenario: Doble clic
- **WHEN** el usuario hace doble clic en "Ingresar"
- **THEN** se envía una sola request y el botón muestra el estado de carga hasta la respuesta

#### Scenario: Límite de intentos
- **WHEN** el login responde 429
- **THEN** la página muestra el `detail` de la respuesta en una alerta y el formulario vuelve a estar disponible

### Requirement: Inicio de sesión
La página `/login` SHALL pedir email y contraseña. Ante un login exitoso SHALL navegar a la ruta del parámetro `volver` si es una ruta interna que empieza con `/panel`, o a `/panel` en cualquier otro caso. Ante 401 SHALL mostrar "Email o contraseña incorrectos." y vaciar la contraseña.

#### Scenario: Login con destino
- **WHEN** el usuario abre `/login?volver=/panel/pacientes` e inicia sesión correctamente
- **THEN** la página navega a `/panel/pacientes`

#### Scenario: Destino externo descartado
- **WHEN** el usuario abre `/login?volver=https://otro.example` o `/login?volver=//otro.example` e inicia sesión correctamente
- **THEN** la página navega a `/panel`

#### Scenario: Credenciales incorrectas
- **WHEN** el login responde 401
- **THEN** la página muestra "Email o contraseña incorrectos.", vacía la contraseña y no navega

### Requirement: Login con sesión abierta
Al abrir `/login` o `/registro` con una sesión válida, el frontend SHALL navegar directamente a `/panel`.

#### Scenario: Usuario ya logueado
- **WHEN** un usuario con sesión válida abre `/login`
- **THEN** la página navega a `/panel` sin mostrar el formulario

### Requirement: Verificación del email desde el link
La página `/verificar-email?token=<t>` SHALL enviar el token a la verificación de la API automáticamente, mostrar un estado de carga y luego el resultado. Tras leer el token SHALL quitarlo de la URL visible sin agregar una entrada al historial.

#### Scenario: Token válido
- **WHEN** el usuario abre el link de verificación con un token vigente
- **THEN** la página muestra "Tu email quedó verificado." con un enlace al panel, y la URL queda en `/verificar-email`

#### Scenario: Token vencido
- **WHEN** la verificación responde 400 con `type` `urn:turnos:error:token-vencido`
- **THEN** la página explica que el link venció y ofrece pedir uno nuevo desde el panel, iniciando sesión si hace falta

#### Scenario: Token inválido o ausente
- **WHEN** la verificación responde 400 con `type` `urn:turnos:error:token-invalido`, o la URL no trae `token`
- **THEN** la página explica que el link no es válido y ofrece un enlace a `/login`

### Requirement: Pedido de recuperación de contraseña
La página `/recuperar` sin token SHALL pedir el email y, ante una respuesta exitosa, mostrar siempre el mismo mensaje que pide revisar el correo, exista o no la cuenta.

#### Scenario: Pedido enviado
- **WHEN** el usuario envía un email con formato válido
- **THEN** la página muestra que, si existe una cuenta con ese email, recibirá un link válido por 1 hora

### Requirement: Restablecimiento de contraseña desde el link
La página `/recuperar?token=<t>` SHALL quitar el token de la URL visible y pedir la contraseña nueva dos veces. Las dos deben coincidir y tener al menos 10 caracteres. Ante éxito SHALL mostrar la confirmación con un enlace a `/login`. Ante un token vencido o inválido SHALL ofrecer pedir un link nuevo.

#### Scenario: Restablecimiento exitoso
- **WHEN** el usuario ingresa dos veces la misma contraseña válida
- **THEN** la página confirma el cambio y ofrece un enlace a `/login`

#### Scenario: Confirmación distinta
- **WHEN** las dos contraseñas no coinciden
- **THEN** el formulario no se envía y la confirmación muestra "Las contraseñas no coinciden"

#### Scenario: Link vencido
- **WHEN** el restablecimiento responde 400 con un `type` de token vencido o inválido
- **THEN** la página explica que el link ya no sirve y ofrece un enlace a `/recuperar` para pedir otro

### Requirement: Accesibilidad de los formularios
Cada campo de las páginas de autenticación SHALL tener una etiqueta visible asociada y el `autocomplete` correspondiente (`email`, `current-password` o `new-password`). Los mensajes de error y de resultado SHALL anunciarse a tecnologías de asistencia.

#### Scenario: Lector de pantalla tras un error
- **WHEN** el login falla con 401
- **THEN** la alerta de error tiene `role="alert"` y el campo contraseña conserva su etiqueta "Contraseña"
