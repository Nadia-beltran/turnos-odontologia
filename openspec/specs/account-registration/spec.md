# account-registration Specification

## Purpose

Permite que un odontólogo dé de alta su consultorio sin intervención humana, verifique su email para activarlo y que el sistema cree el administrador SaaS inicial (US-001, US-002, RN-AU-01 a RN-AU-04, RN-AU-07, RN-SG-01).

## Requirements

### Requirement: Alta del consultorio en una sola operación
Un registro válido SHALL crear, en una única transacción, el consultorio en estado `PENDIENTE_VERIFICACION` y plan `GRATUITO`, un usuario `ODONTOLOGO` con email sin verificar, el sillón `Sillón 1`, las prestaciones sugeridas (Consulta 30 min, Limpieza 45, Arreglo/obturación 45, Extracción 60 y Control 20), el horario por defecto (lunes a viernes de 9 a 18), un token de verificación y una notificación `VERIFICACION_EMAIL` pendiente para ese email.

#### Scenario: Registro exitoso
- **GIVEN** (DADO) que no existe ningún usuario con el email `odontologa.ficticia@example.com`
- **WHEN** (CUANDO) se envía un registro con nombre de consultorio `Consultorio Prueba Norte`, nombre `Ana Ficticia`, ese email y una contraseña de 12 caracteres
- **THEN** (ENTONCES) la respuesta es 202, existe un consultorio `PENDIENTE_VERIFICACION` y `GRATUITO` con ese nombre, un usuario `ODONTOLOGO` de ese consultorio con `email_verificado` falso, un único sillón `Sillón 1`, cinco prestaciones sugeridas, cinco franjas de horario y una notificación `VERIFICACION_EMAIL` `PENDIENTE` para ese email y ese consultorio

#### Scenario: Email con mayúsculas y espacios
- **WHEN** (CUANDO) se registra el email ` Odontologa.Ficticia@Example.com `
- **THEN** (ENTONCES) el usuario queda guardado con el email `odontologa.ficticia@example.com`

#### Scenario: Falla a mitad del alta
- **GIVEN** (DADO) un registro válido en el que uno de los pasos del alta falla después de crear el consultorio
- **WHEN** (CUANDO) la transacción se revierte
- **THEN** (ENTONCES) no queda consultorio, usuario, sillón, prestación, franja de horario, token ni notificación de ese registro

### Requirement: Datos de registro válidos
El registro MUST exigir nombre del consultorio, nombre del odontólogo, email con formato válido y contraseña de al menos 10 caracteres (RN-AU-04), respetando los largos máximos del esquema. Un registro inválido SHALL responder 400 con el detalle por campo y no crear nada.

#### Scenario: Contraseña corta
- **WHEN** (CUANDO) se envía un registro con una contraseña de 9 caracteres
- **THEN** (ENTONCES) la respuesta es 400, `errors` incluye el campo de la contraseña y no se crea ningún dato

#### Scenario: Contraseña en el mínimo
- **WHEN** (CUANDO) se envía un registro válido con una contraseña de exactamente 10 caracteres
- **THEN** (ENTONCES) el registro se acepta

#### Scenario: Campo faltante
- **WHEN** (CUANDO) se envía un registro sin nombre del consultorio
- **THEN** (ENTONCES) la respuesta es 400 y `errors` incluye ese campo

### Requirement: Contraseña guardada con BCrypt
La contraseña MUST guardarse solo como hash BCrypt. Ni la contraseña ni su hash SHALL aparecer en respuestas ni en logs.

#### Scenario: Hash en la base
- **WHEN** (CUANDO) se completa un registro con la contraseña ficticia `clave-ficticia-123`
- **THEN** (ENTONCES) `password_hash` del usuario es un hash BCrypt que valida esa contraseña y no contiene el texto original

### Requirement: Email ya registrado sin revelar la cuenta
Un registro con un email que ya pertenece a un usuario SHALL responder exactamente igual que un registro exitoso (US-001: no revela si la cuenta existe) y MUST NOT crear datos ni encolar emails.

#### Scenario: Email existente
- **GIVEN** (DADO) un usuario existente con el email `ya.registrada@example.com`
- **WHEN** (CUANDO) se envía un registro válido con `YA.REGISTRADA@example.com`
- **THEN** (ENTONCES) la respuesta tiene el mismo estado y cuerpo que un registro exitoso, y no se crea consultorio, usuario ni notificación

### Requirement: Slug único derivado del nombre
El alta SHALL asignar al consultorio un slug único derivado de su nombre, en minúsculas, solo con letras sin acentos, números y guiones, de 3 a 60 caracteres (RN-AU-07). Si el slug derivado ya existe, MUST asignar otro slug válido y único.

#### Scenario: Slug a partir del nombre
- **WHEN** (CUANDO) se registra el consultorio `Consultorio Ñandú Sur`
- **THEN** (ENTONCES) su slug es `consultorio-nandu-sur`

#### Scenario: Slug repetido
- **GIVEN** (DADO) un consultorio existente con slug `consultorio-nandu-sur`
- **WHEN** (CUANDO) se registra otro consultorio llamado `Consultorio Ñandú Sur`
- **THEN** (ENTONCES) el nuevo consultorio recibe un slug distinto, válido y único, y el registro no falla

#### Scenario: Nombre sin caracteres utilizables
- **WHEN** (CUANDO) se registra un consultorio llamado `**`
- **THEN** (ENTONCES) el consultorio recibe un slug válido de 3 a 60 caracteres

### Requirement: Verificación del email
Un token de verificación vigente y sin usar SHALL marcar el email del usuario como verificado, pasar el consultorio de `PENDIENTE_VERIFICACION` a `ACTIVO` (RN-AU-02) y dejar el token inutilizable. El token vence a las 48 h (KB 11).

#### Scenario: Token vigente
- **GIVEN** (DADO) un odontólogo recién registrado con su token de verificación emitido hace 1 h
- **WHEN** (CUANDO) se envía ese token a la verificación
- **THEN** (ENTONCES) la respuesta es exitosa, el usuario tiene `email_verificado` verdadero y el consultorio está `ACTIVO`

#### Scenario: Token vencido
- **GIVEN** (DADO) un token de verificación emitido hace 49 h
- **WHEN** (CUANDO) se envía a la verificación
- **THEN** (ENTONCES) la respuesta es 400 con un `type` que indica token vencido, y el consultorio sigue `PENDIENTE_VERIFICACION`

#### Scenario: Token reutilizado o inexistente
- **WHEN** (CUANDO) se envía un token ya usado o uno que nunca se emitió
- **THEN** (ENTONCES) la respuesta es 400 con un `type` de token inválido y no cambia ningún dato

#### Scenario: Consultorio suspendido
- **GIVEN** (DADO) un consultorio `SUSPENDIDO` cuyo odontólogo tiene un token de verificación vigente
- **WHEN** (CUANDO) se envía ese token
- **THEN** (ENTONCES) el email queda verificado y el consultorio sigue `SUSPENDIDO`

### Requirement: Tokens de cuenta guardados solo como hash
Los tokens de verificación y de recuperación MUST tener al menos 128 bits aleatorios, y su registro SHALL guardar solo el hash SHA-256, nunca el token en claro (RN-SG-01). El token no SHALL escribirse en los logs.

#### Scenario: Registro del token
- **WHEN** (CUANDO) se emite un token de verificación
- **THEN** (ENTONCES) el registro del token contiene un hash SHA-256 de 64 caracteres hexadecimales y no contiene el token enviado por email

### Requirement: Reenvío del link de verificación
Un `ODONTOLOGO` con sesión y email sin verificar SHALL poder pedir un nuevo link de verificación (US-002): se emite un token nuevo con el mismo vencimiento de 48 h y se encola una nueva notificación `VERIFICACION_EMAIL` para su email. Si el email ya está verificado, el pedido MUST rechazarse sin encolar nada.

#### Scenario: Reenvío con token vencido
- **GIVEN** (DADO) un odontólogo con sesión, email sin verificar y un token de verificación emitido hace 49 h
- **WHEN** (CUANDO) pide el reenvío y después envía el token nuevo a la verificación
- **THEN** (ENTONCES) se encola una notificación `VERIFICACION_EMAIL` nueva para su email, y la verificación con el token nuevo deja el consultorio `ACTIVO`

#### Scenario: Email ya verificado
- **GIVEN** (DADO) un odontólogo con sesión y email verificado
- **WHEN** (CUANDO) pide el reenvío
- **THEN** (ENTONCES) la respuesta es 409 y no se encola ninguna notificación

#### Scenario: Sin sesión
- **WHEN** (CUANDO) se pide el reenvío sin sesión
- **THEN** (ENTONCES) la respuesta es 401 y no se encola ninguna notificación

### Requirement: Administrador SaaS inicial
Al arrancar, si están definidas las variables del administrador y no existe un usuario con ese email, el sistema SHALL crear un usuario `ADMIN_SAAS` sin consultorio, con email normalizado y verificado y contraseña BCrypt. Si ya existe, MUST NOT modificarlo.

#### Scenario: Primer arranque
- **GIVEN** (DADO) las variables del administrador con el email `admin.ficticio@example.com` y una contraseña de 16 caracteres, y ningún usuario con ese email
- **WHEN** (CUANDO) el backend arranca
- **THEN** (ENTONCES) existe un usuario `ADMIN_SAAS` con ese email, sin consultorio y con `email_verificado` verdadero

#### Scenario: Administrador existente
- **GIVEN** (DADO) un `ADMIN_SAAS` ya creado con ese email
- **WHEN** (CUANDO) el backend vuelve a arrancar con otra contraseña en la variable
- **THEN** (ENTONCES) el usuario no cambia y sigue existiendo uno solo con ese email

#### Scenario: Contraseña del administrador corta
- **WHEN** (CUANDO) el backend arranca con una contraseña de administrador de menos de 10 caracteres
- **THEN** (ENTONCES) el arranque falla con un mensaje que nombra la variable, sin mostrar su valor

#### Scenario: Variables ausentes en desarrollo
- **WHEN** (CUANDO) el backend arranca en el perfil `dev` sin las variables del administrador
- **THEN** (ENTONCES) arranca sin crear ningún `ADMIN_SAAS`
