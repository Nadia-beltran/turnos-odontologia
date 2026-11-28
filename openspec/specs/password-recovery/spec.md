# password-recovery Specification

## Purpose

Permite que un usuario del panel que olvidó su contraseña la restablezca con un link de un solo uso enviado por email, sin revelar qué emails tienen cuenta (US-004, RN-AU-04, RN-SG-01).

## Requirements

### Requirement: Pedido de recuperación sin revelar la cuenta
Un pedido de recuperación SHALL responder siempre con el mismo estado y cuerpo, exista o no una cuenta con ese email. Si existe un usuario activo de un consultorio con ese email (normalizado), MUST emitirse un token que vence en 1 h y encolarse una notificación `RECUPERACION_CONTRASENA` con el link para ese email.

#### Scenario: Cuenta existente
- **GIVEN** (DADO) un `ODONTOLOGO` activo con el email `odontologa.ficticia@example.com`
- **WHEN** (CUANDO) se pide la recuperación para `Odontologa.Ficticia@example.com`
- **THEN** (ENTONCES) la respuesta es 202 y existe una notificación `RECUPERACION_CONTRASENA` `PENDIENTE` para ese email, en el consultorio del usuario

#### Scenario: Cuenta inexistente
- **WHEN** (CUANDO) se pide la recuperación para `nadie@example.com`
- **THEN** (ENTONCES) la respuesta tiene el mismo estado y cuerpo que con una cuenta existente, y no se encola ninguna notificación

#### Scenario: Usuario inactivo o administrador
- **GIVEN** (DADO) un usuario con `activo` falso, o un `ADMIN_SAAS`
- **WHEN** (CUANDO) se pide la recuperación para su email
- **THEN** (ENTONCES) la respuesta es la misma que con una cuenta existente y no se encola ninguna notificación

#### Scenario: Email con formato inválido
- **WHEN** (CUANDO) se pide la recuperación con el texto `no-es-un-email`
- **THEN** (ENTONCES) la respuesta es 400 y `errors` incluye el campo del email

### Requirement: Restablecimiento con token de un solo uso
Un token de recuperación vigente y sin usar, junto con una contraseña nueva de al menos 10 caracteres, SHALL reemplazar el hash BCrypt de la contraseña y dejar el token inutilizable.

#### Scenario: Restablecimiento exitoso
- **GIVEN** (DADO) un usuario con un token de recuperación emitido hace 30 minutos
- **WHEN** (CUANDO) restablece con ese token y la contraseña `nueva-clave-ficticia`
- **THEN** (ENTONCES) la respuesta es exitosa, el login con la contraseña nueva abre sesión y el login con la anterior responde 401

#### Scenario: Token reutilizado
- **GIVEN** (DADO) un token de recuperación ya usado con éxito
- **WHEN** (CUANDO) se intenta restablecer otra vez con él
- **THEN** (ENTONCES) la respuesta es 400 con un `type` de token inválido y la contraseña no cambia

### Requirement: Token de recuperación vencido
Un token de recuperación emitido hace más de 1 h MUST rechazarse sin cambiar la contraseña.

#### Scenario: Token vencido
- **GIVEN** (DADO) un token de recuperación emitido hace 61 minutos
- **WHEN** (CUANDO) se intenta restablecer con él
- **THEN** (ENTONCES) la respuesta es 400 y la contraseña sigue siendo la anterior

### Requirement: Contraseña nueva válida
Una contraseña nueva de menos de 10 caracteres MUST rechazarse con 400 y el detalle por campo, sin consumir el token.

#### Scenario: Contraseña corta
- **GIVEN** (DADO) un token de recuperación vigente
- **WHEN** (CUANDO) se intenta restablecer con una contraseña de 9 caracteres
- **THEN** (ENTONCES) la respuesta es 400 con `errors` en el campo de la contraseña, y un intento posterior con el mismo token y una contraseña válida tiene éxito
