# patient-registry Specification

## Purpose

Registra a los pacientes de cada consultorio, identificados por su DNI normalizado dentro del consultorio, para que turnos, lista de espera y ficha clínica refieran siempre a la misma persona (RN-PA-01, RN-PA-02).

## Requirements

### Requirement: DNI normalizado
El sistema SHALL guardar el DNI de un paciente solo con dígitos, entre 7 y 9 caracteres (RN-PA-02). Al dar de alta o buscar un paciente, MUST quitar los puntos, espacios y guiones del DNI ingresado. Si queda otro carácter o el largo no está entre 7 y 9, MUST rechazarlo sin guardar nada. La base SHALL rechazar un DNI que no cumpla el formato.

#### Scenario: DNI con puntos
- **GIVEN** (DADO) el consultorio ficticio A
- **WHEN** (CUANDO) se da de alta un paciente con DNI `11.111.111`
- **THEN** (ENTONCES) el paciente queda guardado con DNI `11111111`

#### Scenario: DNI demasiado corto
- **WHEN** (CUANDO) se da de alta un paciente con DNI `123456` (6 dígitos)
- **THEN** (ENTONCES) el alta se rechaza como DNI inválido y no se guarda ningún paciente

#### Scenario: Largos límite
- **WHEN** (CUANDO) se dan de alta pacientes con DNI `1000000` (7 dígitos) y `100000000` (9 dígitos), y otro con `1000000000` (10 dígitos)
- **THEN** (ENTONCES) los dos primeros se aceptan y el tercero se rechaza como DNI inválido

#### Scenario: DNI con letras
- **WHEN** (CUANDO) se da de alta un paciente con DNI `AB111111`
- **THEN** (ENTONCES) el alta se rechaza como DNI inválido; las letras no se descartan para completar un DNI válido

#### Scenario: Insert directo con DNI no normalizado
- **WHEN** (CUANDO) se inserta por SQL una fila de `paciente` con DNI `11.111.111`
- **THEN** (ENTONCES) la base rechaza la inserción

### Requirement: Un paciente por DNI en cada consultorio
Un consultorio MUST NOT tener dos pacientes con el mismo DNI normalizado. El mismo DNI en dos consultorios SHALL corresponder a dos pacientes independientes (RN-PA-01). Un alta con un DNI que ya existe en el consultorio MUST rechazarse con un error de DNI duplicado, sin modificar al paciente existente.

#### Scenario: DNI repetido en el mismo consultorio
- **GIVEN** (DADO) un paciente ficticio con DNI `22222222` en el consultorio A
- **WHEN** (CUANDO) se da de alta en A otro paciente con DNI `22.222.222`
- **THEN** (ENTONCES) el alta se rechaza como DNI duplicado y el paciente existente queda igual

#### Scenario: Mismo DNI en otro consultorio
- **GIVEN** (DADO) un paciente ficticio con DNI `22222222` en el consultorio A
- **WHEN** (CUANDO) se da de alta en el consultorio B un paciente con el mismo DNI
- **THEN** (ENTONCES) el alta se acepta y existen dos pacientes independientes, uno en cada consultorio

### Requirement: Datos obligatorios del paciente
Un paciente SHALL tener nombre y apellido (hasta 80 caracteres), email (hasta 254) y teléfono (hasta 30). La fecha de nacimiento es opcional. Un alta o modificación sin un dato obligatorio, o que exceda un largo, MUST rechazarse sin guardar nada.

#### Scenario: Alta completa
- **WHEN** (CUANDO) se da de alta en A un paciente con nombre `Paciente`, apellido `Ficticio`, DNI `33333333`, email `paciente.ficticio@example.com` y teléfono `+54 11 0000-0000`
- **THEN** (ENTONCES) el paciente queda guardado en A con esos datos y sin fecha de nacimiento

#### Scenario: Sin teléfono
- **WHEN** (CUANDO) se da de alta un paciente sin teléfono
- **THEN** (ENTONCES) el alta se rechaza y no se guarda ningún paciente

### Requirement: Modificación de contacto
El sistema SHALL permitir modificar nombre, apellido, email, teléfono y fecha de nacimiento de un paciente del consultorio. El DNI MUST NOT cambiar. Dos modificaciones concurrentes del mismo paciente MUST NOT pisarse en silencio: la segunda en confirmarse falla.

#### Scenario: Nuevo email
- **GIVEN** (DADO) un paciente ficticio de A con email `viejo@example.com`
- **WHEN** (CUANDO) se modifica su email a `nuevo@example.com`
- **THEN** (ENTONCES) el paciente queda con el email nuevo y el mismo DNI

#### Scenario: Modificaciones concurrentes
- **GIVEN** (DADO) dos operaciones que leyeron la misma versión de un paciente ficticio
- **WHEN** (CUANDO) ambas guardan un teléfono distinto
- **THEN** (ENTONCES) la primera se confirma y la segunda falla por conflicto de concurrencia, sin sobrescribir a la primera

### Requirement: Acciones sobre pacientes auditadas
Cada alta y cada modificación de un paciente SHALL dejar una fila en `auditoria`, en la misma transacción, con la acción, la entidad `paciente`, su id y, en una modificación, los valores previos (RN-SG-02). Los logs de la aplicación MUST NOT contener el DNI, el email ni el teléfono del paciente (RN-SG-06).

#### Scenario: Alta auditada
- **WHEN** (CUANDO) se da de alta un paciente ficticio en A
- **THEN** (ENTONCES) existe una fila de auditoría `PACIENTE_CREADO` con el consultorio A, la entidad `paciente` y el id del paciente

#### Scenario: Modificación auditada
- **GIVEN** (DADO) un paciente ficticio con teléfono `+54 11 0000-0001`
- **WHEN** (CUANDO) se modifica su teléfono
- **THEN** (ENTONCES) existe una fila `PACIENTE_ACTUALIZADO` cuyo detalle incluye el teléfono anterior

#### Scenario: Alta rechazada sin auditoría
- **WHEN** (CUANDO) un alta se rechaza por DNI duplicado
- **THEN** (ENTONCES) no queda ninguna fila de auditoría de esa alta

#### Scenario: DNI fuera de los logs
- **WHEN** (CUANDO) se da de alta y se modifica un paciente ficticio con DNI `44444444`
- **THEN** (ENTONCES) la salida del log de la aplicación no contiene `44444444` ni su email ni su teléfono

### Requirement: Pacientes aislados por consultorio
Los pacientes MUST cumplir el aislamiento entre consultorios de `tenant-isolation`: un paciente de otro consultorio no se lista, no se encuentra por id ni por DNI y no se puede modificar.

#### Scenario: Búsqueda por DNI ajeno
- **GIVEN** (DADO) un paciente ficticio con DNI `55555555` en el consultorio B
- **WHEN** (CUANDO) una operación en el contexto de A busca ese DNI
- **THEN** (ENTONCES) no lo encuentra

#### Scenario: Modificación ajena
- **GIVEN** (DADO) un paciente ficticio del consultorio B
- **WHEN** (CUANDO) una operación en el contexto de A intenta modificarlo por su id
- **THEN** (ENTONCES) la operación falla como paciente inexistente y el paciente de B queda igual
