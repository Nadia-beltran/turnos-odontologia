# clinical-record-access Specification

## Purpose

Define quién puede entrar a la ficha clínica de un paciente y deja constancia de cada lectura, porque son datos de salud: solo el rol `ODONTOLOGO` del consultorio dueño del paciente, y toda lectura queda auditada (RN-CL-02, RN-SG-03, RN-SG-06).

## Requirements

### Requirement: Ficha clínica solo para el odontólogo
El sistema SHALL permitir leer y escribir la ficha clínica de un paciente únicamente a un usuario con rol `ODONTOLOGO` (RN-CL-02). Una request sin sesión MUST rechazarse como no autenticada y una request con otro rol MUST rechazarse como prohibida, sin devolver ningún dato de la ficha. `ADMIN_SAAS` MUST NOT acceder a la ficha de ningún paciente (RN-SG-03).

#### Scenario: Odontólogo del consultorio
- **GIVEN** (DADO) una sesión de `ODONTOLOGO` del consultorio ficticio A y un paciente ficticio de A
- **WHEN** (CUANDO) pide el odontograma o las evoluciones de ese paciente
- **THEN** (ENTONCES) la respuesta es exitosa y devuelve la ficha de ese paciente

#### Scenario: Rol de recepción
- **GIVEN** (DADO) una sesión de `RECEPCION` del consultorio A y un paciente ficticio de A
- **WHEN** (CUANDO) pide o intenta escribir el odontograma o las evoluciones de ese paciente
- **THEN** (ENTONCES) la respuesta es 403 en formato Problem Details y no devuelve ningún dato de la ficha

#### Scenario: Administrador del SaaS
- **GIVEN** (DADO) una sesión de `ADMIN_SAAS`
- **WHEN** (CUANDO) pide la ficha clínica de un paciente ficticio
- **THEN** (ENTONCES) el acceso se rechaza y no devuelve ningún dato de la ficha

#### Scenario: Sin sesión
- **WHEN** (CUANDO) una request sin sesión pide la ficha clínica de un paciente ficticio
- **THEN** (ENTONCES) la respuesta es 401 y no devuelve ningún dato de la ficha

### Requirement: Ficha limitada al consultorio del paciente
La ficha clínica MUST cumplir el aislamiento entre consultorios de `tenant-isolation`. Un pedido sobre un paciente de otro consultorio MUST responderse igual que uno sobre un paciente inexistente, sin revelar que el paciente existe en otro consultorio.

#### Scenario: Paciente de otro consultorio
- **GIVEN** (DADO) un paciente ficticio del consultorio B y una sesión de `ODONTOLOGO` del consultorio A
- **WHEN** (CUANDO) pide la ficha de ese paciente por su id
- **THEN** (ENTONCES) la respuesta es 404 en formato Problem Details, con el mismo cuerpo que para un id inexistente

#### Scenario: Escritura sobre un paciente ajeno
- **GIVEN** (DADO) un paciente ficticio del consultorio B y una sesión de `ODONTOLOGO` del consultorio A
- **WHEN** (CUANDO) intenta registrar un estado del odontograma o una evolución para ese paciente
- **THEN** (ENTONCES) la respuesta es 404 y la ficha del paciente de B queda sin registros nuevos

### Requirement: Cada lectura de la ficha auditada
Toda lectura exitosa de la ficha clínica de un paciente SHALL dejar una fila en `auditoria` con la acción `FICHA_LEIDA`, el consultorio, el usuario que leyó, el id del paciente y la sección leída (RN-CL-02). El registro MUST confirmarse junto con la lectura: no puede haber una lectura entregada sin su fila de auditoría.

#### Scenario: Lectura del odontograma
- **GIVEN** (DADO) una sesión de `ODONTOLOGO` de A y un paciente ficticio de A
- **WHEN** (CUANDO) pide el odontograma de ese paciente
- **THEN** (ENTONCES) existe una fila `FICHA_LEIDA` con el consultorio A, el usuario de la sesión, el id del paciente y la sección del odontograma

#### Scenario: Lectura de las evoluciones
- **WHEN** (CUANDO) la misma sesión pide las evoluciones de ese paciente
- **THEN** (ENTONCES) existe otra fila `FICHA_LEIDA` con la sección de evoluciones

#### Scenario: Dos lecturas seguidas
- **WHEN** (CUANDO) la misma sesión pide dos veces el odontograma del mismo paciente
- **THEN** (ENTONCES) quedan dos filas `FICHA_LEIDA`, una por lectura

### Requirement: Lectura rechazada sin rastro de auditoría
Un pedido de ficha que se rechaza por rol, por falta de sesión o por paciente inexistente o ajeno MUST NOT dejar una fila `FICHA_LEIDA`, porque no hubo lectura de datos clínicos.

#### Scenario: Rechazo por rol
- **WHEN** (CUANDO) una sesión de `RECEPCION` pide la ficha de un paciente ficticio de su consultorio y recibe 403
- **THEN** (ENTONCES) no existe ninguna fila `FICHA_LEIDA` de ese paciente

#### Scenario: Rechazo por paciente ajeno
- **WHEN** (CUANDO) una sesión de `ODONTOLOGO` de A pide la ficha de un paciente de B y recibe 404
- **THEN** (ENTONCES) no existe ninguna fila `FICHA_LEIDA` de ese paciente

### Requirement: Datos clínicos fuera de logs, URLs y auditoría
El sistema MUST NOT escribir el texto de una evolución, la nota de un registro del odontograma ni el DNI del paciente en los logs de la aplicación, en una URL ni en el detalle de una fila de `auditoria`. En esos lugares solo pueden figurar identificadores (RN-SG-01, RN-SG-06).

#### Scenario: Texto clínico fuera del log
- **WHEN** (CUANDO) se registra una evolución con el texto ficticio `TEXTO-CLINICO-FICTICIO` y un registro del odontograma con la nota ficticia `NOTA-FICTICIA`, y después se leen ambas secciones
- **THEN** (ENTONCES) la salida del log de la aplicación no contiene `TEXTO-CLINICO-FICTICIO` ni `NOTA-FICTICIA` ni el DNI del paciente

#### Scenario: Texto clínico fuera de la auditoría
- **WHEN** (CUANDO) se registra esa evolución y ese registro del odontograma
- **THEN** (ENTONCES) ninguna fila de `auditoria` contiene `TEXTO-CLINICO-FICTICIO` ni `NOTA-FICTICIA`

#### Scenario: Identificación por id en la ruta
- **WHEN** (CUANDO) se pide la ficha de un paciente ficticio
- **THEN** (ENTONCES) la ruta identifica al paciente por su id y no contiene su DNI ni ningún dato clínico
