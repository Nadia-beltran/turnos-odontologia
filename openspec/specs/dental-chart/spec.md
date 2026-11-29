# dental-chart Specification

## Purpose

Guarda el odontograma de cada paciente como registros inalterables por pieza y cara en notación FDI, de los que se derivan el estado vigente y el historial, para que la historia clínica sea trazable y no se pueda reescribir (RN-CL-01, RN-CL-03, Ley 26.529).

## Requirements

### Requirement: Registro de un estado por pieza y cara
El sistema SHALL permitir registrar, para un paciente del consultorio, el estado de una pieza y una cara, con su situación y una nota opcional de hasta 500 caracteres. Cada registro SHALL guardar el usuario que lo hizo y el instante en UTC, asignados por el servidor. Un registro sin pieza, cara, estado o situación MUST rechazarse sin guardar nada.

#### Scenario: Registro completo
- **GIVEN** (DADO) un paciente ficticio del consultorio A
- **WHEN** (CUANDO) el odontólogo registra la pieza `11`, cara `OCLUSAL`, estado `CARIES`, situación `EXISTENTE` y la nota ficticia `NOTA-FICTICIA`
- **THEN** (ENTONCES) el registro queda guardado con esos datos, con el usuario de la sesión como autor y con un instante en UTC

#### Scenario: Registro sin cara
- **WHEN** (CUANDO) se intenta registrar la pieza `11` sin cara
- **THEN** (ENTONCES) el alta se rechaza como solicitud inválida y no se guarda ningún registro

#### Scenario: Nota demasiado larga
- **WHEN** (CUANDO) se intenta registrar una pieza con una nota de 501 caracteres
- **THEN** (ENTONCES) el alta se rechaza como solicitud inválida y no se guarda ningún registro

#### Scenario: Autor y fecha no los elige el cliente
- **WHEN** (CUANDO) la solicitud incluye un autor o una fecha de registro
- **THEN** (ENTONCES) el registro guardado lleva el usuario de la sesión y el instante del servidor, y los valores enviados se ignoran

### Requirement: Solo códigos FDI existentes
Una pieza SHALL identificarse con un código FDI de dos dígitos que exista: `11`–`18`, `21`–`28`, `31`–`38` y `41`–`48` en la dentición permanente, y `51`–`55`, `61`–`65`, `71`–`75` y `81`–`85` en la temporaria (RN-CL-03). Cualquier otro valor MUST rechazarse, y la base MUST rechazarlo también ante una inserción directa.

#### Scenario: Piezas de las dos denticiones
- **WHEN** (CUANDO) se registran las piezas `11`, `48`, `51` y `85`
- **THEN** (ENTONCES) los cuatro registros quedan guardados

#### Scenario: Código inexistente en el rango
- **WHEN** (CUANDO) se intenta registrar la pieza `19`, la `20` o la `56`
- **THEN** (ENTONCES) cada alta se rechaza como solicitud inválida y no se guarda ningún registro

#### Scenario: Código fuera de todo rango
- **WHEN** (CUANDO) se intenta registrar la pieza `0` o la `99`
- **THEN** (ENTONCES) el alta se rechaza y no se guarda ningún registro

#### Scenario: Insert directo con pieza inválida
- **WHEN** (CUANDO) se inserta por SQL una fila del odontograma con pieza `19`
- **THEN** (ENTONCES) la base rechaza la inserción

### Requirement: Catálogo cerrado de estados y situaciones
El estado de una pieza SHALL ser uno de un catálogo cerrado y la situación SHALL ser `EXISTENTE`, `A_REALIZAR` o `REALIZADO`. Un valor fuera del catálogo MUST rechazarse, y la base MUST rechazarlo también ante una inserción directa. El catálogo de estados de v1 es **provisorio** hasta que se cierre PA-05.

#### Scenario: Estado del catálogo
- **WHEN** (CUANDO) se registra una pieza con estado `OBTURADO` y situación `REALIZADO`
- **THEN** (ENTONCES) el registro queda guardado con ese estado y esa situación

#### Scenario: Estado fuera del catálogo
- **WHEN** (CUANDO) se intenta registrar una pieza con el estado `ESTADO-INEXISTENTE`
- **THEN** (ENTONCES) el alta se rechaza como solicitud inválida y no se guarda ningún registro

#### Scenario: Insert directo con estado fuera del catálogo
- **WHEN** (CUANDO) se inserta por SQL una fila del odontograma con un estado que no está en el catálogo
- **THEN** (ENTONCES) la base rechaza la inserción

### Requirement: Estado vigente por pieza y cara
El sistema SHALL devolver, para un paciente, el estado vigente de cada pieza y cara con registros: el último registro por fecha para esa combinación. Una pieza o cara sin ningún registro MUST NOT aparecer en el estado vigente, y el sistema MUST NOT inventar un estado por defecto.

#### Scenario: Último registro de la misma cara
- **GIVEN** (DADO) un paciente con un registro de la pieza `11` cara `OCLUSAL` en estado `CARIES` y, después, otro de la misma pieza y cara en estado `OBTURADO`
- **WHEN** (CUANDO) se pide su odontograma
- **THEN** (ENTONCES) el estado vigente de `11`/`OCLUSAL` es `OBTURADO` y aparece una sola vez

#### Scenario: Caras independientes
- **GIVEN** (DADO) un paciente con la pieza `11` cara `OCLUSAL` en `OBTURADO` y la pieza `11` cara `MESIAL` en `CARIES`
- **WHEN** (CUANDO) se pide su odontograma
- **THEN** (ENTONCES) el estado vigente incluye las dos caras con su estado propio

#### Scenario: Pieza sin registros
- **GIVEN** (DADO) un paciente con registros solo de la pieza `11`
- **WHEN** (CUANDO) se pide su odontograma
- **THEN** (ENTONCES) ninguna otra pieza aparece en el estado vigente

#### Scenario: Paciente sin odontograma
- **GIVEN** (DADO) un paciente ficticio sin ningún registro
- **WHEN** (CUANDO) se pide su odontograma
- **THEN** (ENTONCES) la respuesta es exitosa, con el estado vigente vacío

### Requirement: Historial completo por pieza
El sistema SHALL devolver el historial de los registros de una pieza, ordenado por fecha, con todos los registros que existan para esa pieza, incluidos los que fueron reemplazados, y con el autor y la fecha de cada uno. Un registro MUST NOT desaparecer del historial por haber sido corregido.

#### Scenario: Historial con una corrección
- **GIVEN** (DADO) un paciente con un registro de la pieza `11` en `CARIES` y otro posterior que lo reemplaza en `OBTURADO`
- **WHEN** (CUANDO) se pide el historial de la pieza `11`
- **THEN** (ENTONCES) aparecen los dos registros, en orden cronológico, cada uno con su autor y su fecha

#### Scenario: Historial de una pieza sin registros
- **WHEN** (CUANDO) se pide el historial de una pieza sin registros
- **THEN** (ENTONCES) la respuesta es exitosa y el historial está vacío

### Requirement: Corrección como registro nuevo por referencia
Una corrección del odontograma SHALL ser un registro nuevo que referencie al registro corregido, sin modificarlo ni borrarlo (RN-CL-01). El registro referenciado MUST ser del mismo paciente, pieza y cara, y MUST NOT estar ya referenciado por otra corrección. Una referencia que no cumpla eso MUST rechazarse sin guardar nada.

#### Scenario: Corrección válida
- **GIVEN** (DADO) un registro de la pieza `11` cara `OCLUSAL` en `CARIES`
- **WHEN** (CUANDO) se registra `OBTURADO` para la misma pieza y cara referenciando a ese registro
- **THEN** (ENTONCES) existen los dos registros, el nuevo referencia al anterior, el anterior queda intacto y el estado vigente es `OBTURADO`

#### Scenario: Referencia a otra pieza
- **GIVEN** (DADO) un registro de la pieza `11` cara `OCLUSAL`
- **WHEN** (CUANDO) se intenta registrar la pieza `12` referenciando a ese registro
- **THEN** (ENTONCES) el alta se rechaza como solicitud inválida y no se guarda ningún registro

#### Scenario: Registro ya corregido
- **GIVEN** (DADO) un registro que ya fue referenciado por una corrección
- **WHEN** (CUANDO) se intenta registrar otra corrección que lo referencie
- **THEN** (ENTONCES) el alta se rechaza y el odontograma queda con los registros que ya tenía

#### Scenario: Referencia inexistente
- **WHEN** (CUANDO) se intenta registrar una corrección que referencia un id de registro inexistente
- **THEN** (ENTONCES) el alta se rechaza y no se guarda ningún registro

### Requirement: Odontograma inalterable
Un registro del odontograma MUST NOT poder modificarse ni borrarse una vez guardado, ni desde la aplicación ni con una sentencia SQL directa (RN-CL-01, DD-10).

#### Scenario: Intento de modificación por SQL
- **GIVEN** (DADO) un registro del odontograma existente
- **WHEN** (CUANDO) se ejecuta un UPDATE sobre él
- **THEN** (ENTONCES) la base rechaza la sentencia y el registro queda igual

#### Scenario: Intento de borrado por SQL
- **GIVEN** (DADO) un registro del odontograma existente
- **WHEN** (CUANDO) se ejecuta un DELETE sobre él
- **THEN** (ENTONCES) la base rechaza la sentencia y el registro sigue existiendo

#### Scenario: Sin endpoints de edición ni de borrado
- **WHEN** (CUANDO) se intenta modificar o borrar un registro del odontograma por la API
- **THEN** (ENTONCES) no existe ninguna operación que lo permita y la request se rechaza

### Requirement: Registros del odontograma auditados
Cada registro del odontograma SHALL dejar una fila en `auditoria` con la acción `ODONTOGRAMA_REGISTRO`, el consultorio, el usuario, el id del registro y la pieza y la cara, en la misma transacción que el registro (RN-SG-02). Un alta rechazada MUST NOT dejar fila de auditoría.

#### Scenario: Alta auditada
- **WHEN** (CUANDO) se registra la pieza `11` cara `OCLUSAL`
- **THEN** (ENTONCES) existe una fila `ODONTOGRAMA_REGISTRO` con el consultorio, el usuario, el id del registro y la pieza y la cara

#### Scenario: Alta rechazada sin auditoría
- **WHEN** (CUANDO) un alta se rechaza por pieza inválida
- **THEN** (ENTONCES) no queda ninguna fila de auditoría de esa alta ni ningún registro del odontograma

### Requirement: Odontograma aislado por consultorio
Los registros del odontograma MUST cumplir el aislamiento entre consultorios de `tenant-isolation`: los de otro consultorio no se listan, no se encuentran por id y no se pueden referenciar en una corrección. El consultorio de un registro SHALL asignarlo el servidor desde el contexto, nunca el cliente (RN-MT-01, RN-MT-02).

#### Scenario: Odontograma de otro consultorio
- **GIVEN** (DADO) un paciente del consultorio B con registros del odontograma
- **WHEN** (CUANDO) una operación en el contexto de A lista los registros del odontograma
- **THEN** (ENTONCES) no aparece ninguno de los registros de B

#### Scenario: Corrección que referencia un registro ajeno
- **GIVEN** (DADO) un registro del odontograma del consultorio B
- **WHEN** (CUANDO) una operación en el contexto de A intenta registrar una corrección que lo referencia
- **THEN** (ENTONCES) el alta se rechaza como referencia inexistente y el registro de B queda igual

#### Scenario: Alta con consultorio ajeno
- **WHEN** (CUANDO) en el contexto de A se intenta guardar un registro del odontograma con el consultorio B
- **THEN** (ENTONCES) la operación se rechaza y no se guarda ningún registro
