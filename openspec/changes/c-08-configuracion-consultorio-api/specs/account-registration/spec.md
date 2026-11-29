# Spec Delta

## MODIFIED Requirements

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
