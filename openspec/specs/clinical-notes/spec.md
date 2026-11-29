# clinical-notes Specification

## Purpose

Guarda las evoluciones clínicas de cada paciente como notas inalterables, opcionalmente asociadas al turno en que se escribieron, de modo que una corrección se agregue sin borrar lo anterior (RN-CL-01, DD-10, Ley 26.529).

## Requirements

### Requirement: Alta de una evolución
El sistema SHALL permitir registrar, para un paciente del consultorio, una evolución con un texto obligatorio de hasta 5000 caracteres. Cada evolución SHALL guardar el usuario autor y el instante en UTC, asignados por el servidor. Una evolución con texto vacío, en blanco o más largo que el máximo MUST rechazarse sin guardar nada.

#### Scenario: Evolución registrada
- **GIVEN** (DADO) un paciente ficticio del consultorio A
- **WHEN** (CUANDO) el odontólogo registra una evolución con el texto ficticio `TEXTO-CLINICO-FICTICIO`
- **THEN** (ENTONCES) la evolución queda guardada con ese texto, el usuario de la sesión como autor y un instante en UTC

#### Scenario: Texto en blanco
- **WHEN** (CUANDO) se intenta registrar una evolución con el texto vacío o solo con espacios
- **THEN** (ENTONCES) el alta se rechaza como solicitud inválida y no se guarda ninguna evolución

#### Scenario: Texto demasiado largo
- **WHEN** (CUANDO) se intenta registrar una evolución con 5001 caracteres
- **THEN** (ENTONCES) el alta se rechaza como solicitud inválida y no se guarda ninguna evolución

#### Scenario: Autor y fecha no los elige el cliente
- **WHEN** (CUANDO) la solicitud incluye un autor o una fecha
- **THEN** (ENTONCES) la evolución guardada lleva el usuario de la sesión y el instante del servidor, y los valores enviados se ignoran

### Requirement: Turno asociado opcional y del mismo paciente
Una evolución SHALL poder asociarse a un turno, o quedar sin turno. Si se indica un turno, MUST ser un turno del mismo paciente y del mismo consultorio; en cualquier otro caso el alta MUST rechazarse sin guardar nada.

#### Scenario: Evolución asociada a un turno
- **GIVEN** (DADO) un paciente ficticio de A con un turno ficticio propio
- **WHEN** (CUANDO) se registra una evolución indicando ese turno
- **THEN** (ENTONCES) la evolución queda guardada asociada a ese turno

#### Scenario: Evolución sin turno
- **WHEN** (CUANDO) se registra una evolución sin indicar turno
- **THEN** (ENTONCES) la evolución queda guardada sin turno asociado

#### Scenario: Turno de otro paciente
- **GIVEN** (DADO) dos pacientes ficticios de A, cada uno con un turno propio
- **WHEN** (CUANDO) se intenta registrar una evolución del primero indicando el turno del segundo
- **THEN** (ENTONCES) el alta se rechaza como solicitud inválida y no se guarda ninguna evolución

#### Scenario: Turno inexistente
- **WHEN** (CUANDO) se intenta registrar una evolución indicando un id de turno inexistente
- **THEN** (ENTONCES) el alta se rechaza y no se guarda ninguna evolución

### Requirement: Rectificación como evolución nueva por referencia
Una corrección de una evolución SHALL ser una evolución nueva que referencie a la original, sin modificarla ni borrarla (RN-CL-01). La evolución referenciada MUST ser del mismo paciente y MUST NOT estar ya rectificada. Una referencia que no cumpla eso MUST rechazarse sin guardar nada.

#### Scenario: Rectificación válida
- **GIVEN** (DADO) una evolución ficticia de un paciente de A
- **WHEN** (CUANDO) se registra otra evolución del mismo paciente que la referencia como rectificada
- **THEN** (ENTONCES) existen las dos evoluciones, la nueva referencia a la original y la original queda intacta y sigue siendo legible

#### Scenario: Evolución de otro paciente
- **GIVEN** (DADO) una evolución ficticia del paciente 1 de A
- **WHEN** (CUANDO) se intenta registrar una rectificación para el paciente 2 que la referencia
- **THEN** (ENTONCES) el alta se rechaza y no se guarda ninguna evolución

#### Scenario: Evolución ya rectificada
- **GIVEN** (DADO) una evolución que ya fue referenciada por una rectificación
- **WHEN** (CUANDO) se intenta registrar otra rectificación que la referencie
- **THEN** (ENTONCES) el alta se rechaza y las evoluciones del paciente quedan como estaban

#### Scenario: Referencia inexistente
- **WHEN** (CUANDO) se intenta registrar una rectificación que referencia un id de evolución inexistente
- **THEN** (ENTONCES) el alta se rechaza y no se guarda ninguna evolución

### Requirement: Listado cronológico con las rectificaciones visibles
El sistema SHALL devolver todas las evoluciones del paciente ordenadas por fecha, con el autor, la fecha, el turno asociado si lo hay y, en una rectificación, la evolución que rectifica. Una evolución rectificada MUST seguir apareciendo en el listado, marcada como rectificada.

#### Scenario: Listado con una rectificación
- **GIVEN** (DADO) un paciente con una evolución y una rectificación posterior de esa evolución
- **WHEN** (CUANDO) se piden sus evoluciones
- **THEN** (ENTONCES) aparecen las dos en orden cronológico, la original marcada como rectificada y la nueva con la referencia a la original

#### Scenario: Paciente sin evoluciones
- **GIVEN** (DADO) un paciente ficticio sin evoluciones
- **WHEN** (CUANDO) se piden sus evoluciones
- **THEN** (ENTONCES) la respuesta es exitosa y el listado está vacío

### Requirement: Evoluciones inalterables
Una evolución MUST NOT poder modificarse ni borrarse una vez guardada, ni desde la aplicación ni con una sentencia SQL directa (RN-CL-01, DD-10).

#### Scenario: Intento de modificación por SQL
- **GIVEN** (DADO) una evolución existente
- **WHEN** (CUANDO) se ejecuta un UPDATE sobre ella
- **THEN** (ENTONCES) la base rechaza la sentencia y la evolución queda igual

#### Scenario: Intento de borrado por SQL
- **GIVEN** (DADO) una evolución existente
- **WHEN** (CUANDO) se ejecuta un DELETE sobre ella
- **THEN** (ENTONCES) la base rechaza la sentencia y la evolución sigue existiendo

#### Scenario: Sin endpoints de edición ni de borrado
- **WHEN** (CUANDO) se intenta modificar o borrar una evolución por la API
- **THEN** (ENTONCES) no existe ninguna operación que lo permita y la request se rechaza

### Requirement: Evoluciones auditadas
Cada evolución registrada SHALL dejar una fila en `auditoria` con la acción `EVOLUCION_REGISTRO`, el consultorio, el usuario y el id de la evolución, en la misma transacción que el alta (RN-SG-02). El texto de la evolución MUST NOT guardarse en el detalle de la auditoría. Un alta rechazada MUST NOT dejar fila de auditoría.

#### Scenario: Alta auditada
- **WHEN** (CUANDO) se registra una evolución ficticia
- **THEN** (ENTONCES) existe una fila `EVOLUCION_REGISTRO` con el consultorio, el usuario y el id de la evolución, y su detalle no contiene el texto

#### Scenario: Alta rechazada sin auditoría
- **WHEN** (CUANDO) un alta se rechaza por texto en blanco
- **THEN** (ENTONCES) no queda ninguna fila de auditoría de esa alta ni ninguna evolución

### Requirement: Evoluciones aisladas por consultorio
Las evoluciones MUST cumplir el aislamiento entre consultorios de `tenant-isolation`: las de otro consultorio no se listan, no se encuentran por id y no se pueden referenciar en una rectificación. El consultorio de una evolución SHALL asignarlo el servidor desde el contexto, nunca el cliente (RN-MT-01, RN-MT-02).

#### Scenario: Evoluciones de otro consultorio
- **GIVEN** (DADO) un paciente del consultorio B con evoluciones
- **WHEN** (CUANDO) una operación en el contexto de A lista las evoluciones
- **THEN** (ENTONCES) no aparece ninguna de las evoluciones de B

#### Scenario: Rectificación que referencia una evolución ajena
- **GIVEN** (DADO) una evolución del consultorio B
- **WHEN** (CUANDO) una operación en el contexto de A intenta registrar una rectificación que la referencia
- **THEN** (ENTONCES) el alta se rechaza como referencia inexistente y la evolución de B queda igual

#### Scenario: Alta con consultorio ajeno
- **WHEN** (CUANDO) en el contexto de A se intenta guardar una evolución con el consultorio B
- **THEN** (ENTONCES) la operación se rechaza y no se guarda ninguna evolución
