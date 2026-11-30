# appointment-tokens Specification

## Purpose

Permite que un paciente sin cuenta opere sobre su turno con un link opaco enviado por email, sin que una filtración de la base exponga esos links (RN-SG-01, RN-MT-02, RN-TU-07).

## Requirements

### Requirement: Emisión de token de gestión
El sistema SHALL emitir para un turno un token aleatorio de al menos 128 bits y devolverlo en claro una sola vez, para armar el link. En la base MUST quedar solo su hash SHA-256 en hexadecimal (64 caracteres), con vencimiento igual al inicio del turno.

#### Scenario: Token emitido
- **GIVEN** (DADO) un turno ficticio `RESERVADO` que empieza el 2026-12-01 a las 13:00Z
- **WHEN** (CUANDO) se emite su token de gestión
- **THEN** (ENTONCES) se devuelve un token en claro, en la base existe una fila con el SHA-256 de ese token en hexadecimal, ninguna columna contiene el token en claro y el vencimiento es 2026-12-01 13:00Z

#### Scenario: Tokens distintos
- **WHEN** (CUANDO) se emiten tokens para dos turnos distintos
- **THEN** (ENTONCES) los tokens y sus hashes son distintos

### Requirement: Un token vigente por turno
Un turno MUST tener como máximo un token sin revocar. Emitir un token para un turno que ya tiene uno sin revocar MUST rechazarse sin crear otro.

#### Scenario: Segundo token para el mismo turno
- **GIVEN** (DADO) un turno con un token sin revocar
- **WHEN** (CUANDO) se intenta emitir otro token para ese turno
- **THEN** (ENTONCES) la operación falla y el turno sigue con un solo token sin revocar

#### Scenario: Nuevo token después de revocar
- **GIVEN** (DADO) un turno cuyo único token fue revocado
- **WHEN** (CUANDO) se emite un token para ese turno
- **THEN** (ENTONCES) la emisión se acepta

### Requirement: Resolución del token
Con un token vigente, el sistema SHALL devolver el turno y su consultorio, sin que el cliente indique el consultorio (RN-MT-02). Un token inexistente, revocado o vencido MUST rechazarse distinguiendo esos tres casos. Desde el inicio del turno el token está vencido. El rechazo de un token revocado o vencido SHALL identificar el consultorio del turno, para poder mostrar su contacto; el de un token inexistente MUST NOT identificar ningún consultorio.

#### Scenario: Token vigente
- **GIVEN** (DADO) un token emitido para un turno del consultorio A que empieza mañana
- **WHEN** (CUANDO) se resuelve ese token sin consultorio en el contexto
- **THEN** (ENTONCES) se obtiene ese turno y el consultorio A

#### Scenario: Token revocado
- **GIVEN** (DADO) un token revocado de un turno del consultorio A
- **WHEN** (CUANDO) se resuelve
- **THEN** (ENTONCES) la operación falla como token revocado e identifica el consultorio A

#### Scenario: Token en el instante de inicio
- **GIVEN** (DADO) un token del consultorio A cuyo turno empieza exactamente en el instante actual
- **WHEN** (CUANDO) se resuelve
- **THEN** (ENTONCES) la operación falla como token vencido e identifica el consultorio A

#### Scenario: Token desconocido
- **WHEN** (CUANDO) se resuelve un texto que nunca se emitió como token
- **THEN** (ENTONCES) la operación falla como token inexistente, sin identificar ningún consultorio

### Requirement: Revocación de token
El sistema SHALL revocar el token vigente de un turno, registrando la fecha de revocación. Un token revocado MUST NOT volver a resolverse. Revocar un turno sin token vigente MUST terminar sin error y sin cambios.

#### Scenario: Revocación
- **GIVEN** (DADO) un turno con un token vigente
- **WHEN** (CUANDO) se revoca su token
- **THEN** (ENTONCES) el token tiene fecha de revocación y al resolverlo falla como revocado

#### Scenario: Revocar sin token vigente
- **GIVEN** (DADO) un turno sin token sin revocar
- **WHEN** (CUANDO) se revoca su token
- **THEN** (ENTONCES) la operación termina sin error y no cambia ninguna fila

### Requirement: Rotación al reprogramar
Al reprogramar un turno, en la misma transacción, el sistema SHALL revocar el token vigente del original y emitir uno nuevo para el turno nuevo (RN-TU-07). Si la reprogramación falla, el token original MUST seguir vigente.

#### Scenario: Reprogramación exitosa
- **GIVEN** (DADO) un turno con un token vigente
- **WHEN** (CUANDO) se reprograma
- **THEN** (ENTONCES) el token original falla como revocado, se devuelve un token en claro nuevo y ese token resuelve el turno nuevo

#### Scenario: Reprogramación fallida
- **GIVEN** (DADO) un turno con un token vigente
- **WHEN** (CUANDO) la reprogramación falla porque el horario nuevo está ocupado
- **THEN** (ENTONCES) el token original sigue resolviendo el turno original

### Requirement: Token en claro fuera de logs y auditoría
El token en claro MUST NOT escribirse en los logs de la aplicación ni en `auditoria` (RN-SG-01, RN-SG-06).

#### Scenario: Emisión y reprogramación
- **WHEN** (CUANDO) se emite un token y después se reprograma el turno
- **THEN** (ENTONCES) ni la salida del log ni las filas de auditoría contienen ninguno de los dos tokens en claro

### Requirement: Tokens aislados por consultorio
Fuera de la resolución por token, los tokens de gestión MUST cumplir el aislamiento entre consultorios de `tenant-isolation`: un token de otro consultorio no se lista ni se revoca desde el contexto de A.

#### Scenario: Revocación ajena
- **GIVEN** (DADO) un turno del consultorio B con un token vigente
- **WHEN** (CUANDO) una operación en el contexto de A intenta revocar el token de ese turno
- **THEN** (ENTONCES) la operación falla como turno inexistente y el token de B sigue vigente
