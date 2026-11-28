# user-session Specification

## Purpose

Permite que los usuarios del panel inicien y cierren sesión de forma segura y hace que cada request autenticada opere solo sobre el consultorio del usuario en sesión, con roles y auditoría (US-003, DD-11, SU-06, RN-AU-05, RN-AU-06, RN-MT-01, RN-MT-02).

## Requirements

### Requirement: Inicio de sesión con email y contraseña
Un login con email (normalizado a minúsculas) y contraseña correctos de un usuario activo y no bloqueado SHALL abrir una sesión, devolver los datos del usuario actual, registrar la fecha del último login y reiniciar el contador de intentos fallidos. El identificador de sesión MUST cambiar al iniciar sesión.

#### Scenario: Login exitoso
- **GIVEN** (DADO) un `ODONTOLOGO` activo con el email `odontologa.ficticia@example.com`
- **WHEN** (CUANDO) inicia sesión con `Odontologa.Ficticia@example.com` y su contraseña
- **THEN** (ENTONCES) la respuesta es 200 con su id, nombre, email, rol, si su email está verificado y el id, nombre, slug y estado de su consultorio, y se actualiza `ultimo_login_at`

#### Scenario: Cambio del identificador de sesión
- **GIVEN** (DADO) un cliente que ya tiene una cookie de sesión anónima
- **WHEN** (CUANDO) inicia sesión con éxito
- **THEN** (ENTONCES) recibe una cookie de sesión con un valor distinto y la anterior deja de ser válida

#### Scenario: Login con email sin verificar
- **GIVEN** (DADO) un `ODONTOLOGO` con email sin verificar y consultorio `PENDIENTE_VERIFICACION`
- **WHEN** (CUANDO) inicia sesión con credenciales correctas
- **THEN** (ENTONCES) la sesión se abre y la respuesta indica que el email no está verificado

### Requirement: Cookie de sesión segura
La sesión SHALL viajar solo en una cookie `HttpOnly`, `Secure` y `SameSite=Lax`. El identificador de sesión MUST NOT aparecer en el cuerpo de las respuestas ni en URLs.

#### Scenario: Atributos de la cookie
- **WHEN** (CUANDO) un login es exitoso
- **THEN** (ENTONCES) la respuesta incluye una cookie de sesión con los atributos `HttpOnly`, `Secure` y `SameSite=Lax`, y el cuerpo no contiene el identificador de sesión

### Requirement: Login rechazado sin abrir sesión
Un login con email inexistente, contraseña incorrecta o usuario inactivo SHALL responder 401 en formato Problem Details y MUST NOT abrir sesión.

#### Scenario: Contraseña incorrecta
- **GIVEN** (DADO) un usuario existente con el email `odontologa.ficticia@example.com`
- **WHEN** (CUANDO) intenta iniciar sesión con una contraseña incorrecta
- **THEN** (ENTONCES) la respuesta es 401 en formato Problem Details y no hay sesión autenticada

#### Scenario: Email inexistente
- **WHEN** (CUANDO) se intenta iniciar sesión con `nadie@example.com`
- **THEN** (ENTONCES) la respuesta es 401 y no hay sesión autenticada

#### Scenario: Usuario inactivo
- **GIVEN** (DADO) un usuario con `activo` falso
- **WHEN** (CUANDO) inicia sesión con su contraseña correcta
- **THEN** (ENTONCES) la respuesta es 401 y no hay sesión autenticada

### Requirement: Bloqueo por intentos fallidos
Tras 5 intentos de login fallidos consecutivos sobre una misma cuenta, la cuenta MUST quedar bloqueada 15 minutos (RN-AU-05): durante el bloqueo ningún login abre sesión, aunque la contraseña sea correcta. Un login exitoso reinicia el contador.

#### Scenario: Quinto intento fallido
- **GIVEN** (DADO) un usuario con 4 intentos fallidos consecutivos
- **WHEN** (CUANDO) falla un quinto intento y enseguida intenta con la contraseña correcta
- **THEN** (ENTONCES) ambas respuestas son 401 y no se abre sesión

#### Scenario: Fin del bloqueo
- **GIVEN** (DADO) una cuenta bloqueada hace 15 minutos y 1 segundo
- **WHEN** (CUANDO) inicia sesión con la contraseña correcta
- **THEN** (ENTONCES) la sesión se abre y el contador de intentos vuelve a cero

#### Scenario: Fallos no consecutivos
- **GIVEN** (DADO) un usuario que falló 4 veces y después inició sesión con éxito
- **WHEN** (CUANDO) falla otras 4 veces
- **THEN** (ENTONCES) la cuenta no está bloqueada y el siguiente login correcto abre sesión

### Requirement: Usuario actual
Con una sesión válida, la consulta del usuario actual SHALL devolver los mismos datos que el login, leídos en el momento. Sin sesión MUST responder 401 en formato Problem Details.

#### Scenario: Con sesión
- **GIVEN** (DADO) un odontólogo con sesión que verificó su email después de iniciarla
- **WHEN** (CUANDO) consulta el usuario actual
- **THEN** (ENTONCES) la respuesta es 200 e indica el email verificado y el consultorio `ACTIVO`

#### Scenario: Sin sesión
- **WHEN** (CUANDO) se consulta el usuario actual sin cookie de sesión
- **THEN** (ENTONCES) la respuesta es 401 con cuerpo `application/problem+json`

### Requirement: Cierre de sesión
El cierre de sesión SHALL invalidar la sesión en el servidor y expirar la cookie. Cualquier request posterior con esa cookie MUST tratarse como sin sesión.

#### Scenario: Logout
- **GIVEN** (DADO) un usuario con sesión
- **WHEN** (CUANDO) cierra la sesión y después consulta el usuario actual con la misma cookie
- **THEN** (ENTONCES) el cierre responde 204 y la consulta posterior responde 401

### Requirement: Vencimiento por inactividad
Una sesión sin requests durante 8 horas MUST vencer (RN-AU-06). Cada request autenticada reinicia ese plazo.

#### Scenario: Sesión inactiva
- **GIVEN** (DADO) una sesión cuya última request fue hace 8 h y 1 minuto
- **WHEN** (CUANDO) se consulta el usuario actual con esa cookie
- **THEN** (ENTONCES) la respuesta es 401

#### Scenario: Sesión usada recientemente
- **GIVEN** (DADO) una sesión abierta hace 10 h cuya última request fue hace 1 h
- **WHEN** (CUANDO) se consulta el usuario actual
- **THEN** (ENTONCES) la respuesta es 200

### Requirement: Sesión persistente ante reinicios
Las sesiones SHALL guardarse en la base de datos, de modo que una sesión válida siga funcionando después de reiniciar el backend (SU-06).

#### Scenario: Reinicio del backend
- **GIVEN** (DADO) un usuario con sesión
- **WHEN** (CUANDO) el backend se reinicia y el usuario consulta el usuario actual con la misma cookie
- **THEN** (ENTONCES) la respuesta es 200 con sus datos

### Requirement: Protección CSRF en toda modificación
Toda request que modifica estado, incluidas las rutas públicas de autenticación, MUST rechazarse con 403 en formato Problem Details si no trae el header `X-XSRF-TOKEN` coincidente con la cookie `XSRF-TOKEN`. El servidor SHALL entregar esa cookie, legible por el frontend, desde la primera respuesta de la API.

#### Scenario: Login sin token CSRF
- **WHEN** (CUANDO) se envía un login con credenciales correctas sin el header `X-XSRF-TOKEN`
- **THEN** (ENTONCES) la respuesta es 403 y no se abre sesión

#### Scenario: Obtención del token
- **WHEN** (CUANDO) un cliente sin cookies consulta el usuario actual
- **THEN** (ENTONCES) la respuesta 401 incluye la cookie `XSRF-TOKEN` sin el atributo `HttpOnly`, y un login posterior con ese valor en `X-XSRF-TOKEN` se procesa

### Requirement: Rutas cerradas por defecto
Solo el registro, el login, la verificación de email, el pedido de recuperación y el restablecimiento de contraseña SHALL ser accesibles sin sesión. Cualquier otra ruta de la API MUST responder 401 sin sesión.

#### Scenario: Ruta pública
- **WHEN** (CUANDO) se envía un pedido de recuperación sin sesión y con token CSRF
- **THEN** (ENTONCES) la respuesta no es 401

#### Scenario: Ruta no abierta
- **WHEN** (CUANDO) se pide cualquier otra ruta de la API, por ejemplo una inexistente, sin sesión
- **THEN** (ENTONCES) la respuesta es 401 en formato Problem Details

### Requirement: Límite de tasa en autenticación
Las rutas de autenticación MUST limitar la cantidad de requests por IP en una ventana de tiempo configurable. Al superarlo SHALL responder 429 en formato Problem Details sin procesar el pedido. El límite de una IP no afecta a otra.

#### Scenario: Límite superado
- **GIVEN** (DADO) un límite configurado de 3 requests por minuto y una IP que ya hizo 3 pedidos de login en el último minuto
- **WHEN** (CUANDO) esa IP envía un cuarto login
- **THEN** (ENTONCES) la respuesta es 429 y el intento no cuenta para el bloqueo de la cuenta

#### Scenario: Otra IP
- **GIVEN** (DADO) la IP `192.0.2.10` con el límite agotado
- **WHEN** (CUANDO) la IP `192.0.2.20` envía un login
- **THEN** (ENTONCES) el pedido se procesa normalmente

### Requirement: Consultorio de la request tomado de la sesión
En cada request autenticada de un `ODONTOLOGO` o `RECEPCION`, el consultorio del contexto SHALL ser el del usuario en sesión, y MUST ignorarse cualquier identificador de consultorio enviado por el cliente (RN-MT-02). Un `ADMIN_SAAS` no tiene consultorio: sus requests MUST NOT acceder a datos de negocio por el filtro de consultorio.

#### Scenario: Consultorio ajeno en el cuerpo
- **GIVEN** (DADO) un odontólogo del consultorio A con sesión y el id del consultorio B
- **WHEN** (CUANDO) hace una request que crea un dato de negocio enviando el id de B en el cuerpo
- **THEN** (ENTONCES) el dato queda en el consultorio A o la request se rechaza, y B no cambia

#### Scenario: Contexto no heredado
- **GIVEN** (DADO) una request autenticada del consultorio A que terminó
- **WHEN** (CUANDO) el mismo hilo atiende una request sin sesión
- **THEN** (ENTONCES) esa request no tiene consultorio en el contexto

#### Scenario: Administrador sin consultorio
- **GIVEN** (DADO) un `ADMIN_SAAS` con sesión
- **WHEN** (CUANDO) una request suya consulta una entidad de negocio
- **THEN** (ENTONCES) la operación falla sin devolver datos de ningún consultorio

### Requirement: Autorización por rol
Cada usuario autenticado SHALL tener exactamente un rol (`ODONTOLOGO`, `RECEPCION` o `ADMIN_SAAS`) disponible para restringir operaciones. Una operación restringida a otros roles MUST responder 403 en formato Problem Details.

#### Scenario: Rol no permitido
- **GIVEN** (DADO) un usuario `RECEPCION` con sesión y una operación permitida solo a `ODONTOLOGO`
- **WHEN** (CUANDO) la invoca
- **THEN** (ENTONCES) la respuesta es 403 y la operación no se ejecuta

#### Scenario: Rol permitido
- **GIVEN** (DADO) un usuario `ODONTOLOGO` con sesión
- **WHEN** (CUANDO) invoca la misma operación
- **THEN** (ENTONCES) la operación se ejecuta

### Requirement: Actor de auditoría desde la sesión
Una acción auditada durante una request con sesión SHALL registrarse con actor `USUARIO` y el id del usuario en sesión. Sin sesión, el actor SHALL seguir siendo `SISTEMA`.

#### Scenario: Acción con sesión
- **GIVEN** (DADO) un odontólogo con sesión
- **WHEN** (CUANDO) una request suya registra una acción auditada
- **THEN** (ENTONCES) la fila de auditoría tiene actor `USUARIO` y su id de usuario

#### Scenario: Acción sin sesión
- **WHEN** (CUANDO) un proceso sin request registra una acción auditada
- **THEN** (ENTONCES) la fila tiene actor `SISTEMA` y sin usuario

### Requirement: Usuarios y sillones aislados por consultorio
Los usuarios y el sillón SHALL leerse solo dentro del consultorio del contexto, igual que cualquier entidad de negocio. Un `ADMIN_SAAS` MUST NOT aparecer en ningún listado de un consultorio.

#### Scenario: Listado de usuarios
- **GIVEN** (DADO) los consultorios A y B con un odontólogo cada uno, y un `ADMIN_SAAS`
- **WHEN** (CUANDO) una operación en el contexto de A lista usuarios
- **THEN** (ENTONCES) obtiene solo el odontólogo de A

#### Scenario: Sillón ajeno por id
- **GIVEN** (DADO) el sillón del consultorio B
- **WHEN** (CUANDO) una operación en el contexto de A lo busca por su id
- **THEN** (ENTONCES) no lo encuentra
