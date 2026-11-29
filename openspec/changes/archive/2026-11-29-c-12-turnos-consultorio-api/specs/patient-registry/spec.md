## ADDED Requirements

### Requirement: Búsqueda de pacientes
`GET /api/pacientes?q=` SHALL buscar pacientes del consultorio de la sesión. Si `q`, sin puntos, espacios ni guiones, son solo dígitos, busca por DNI exacto normalizado; si no, por apellido que empieza con `q`, sin distinguir mayúsculas. Devuelve hasta 20 pacientes ordenados por apellido y nombre, con id, nombre, apellido, DNI, email y teléfono. Un `q` vacío o de menos de 2 caracteres MUST responder 400. Solo `ODONTOLOGO` y `RECEPCION`.

#### Scenario: Por DNI con puntos
- **GIVEN** (DADO) un paciente ficticio de A con DNI `33333333`
- **WHEN** (CUANDO) se pide `GET /api/pacientes?q=33.333.333`
- **THEN** (ENTONCES) la respuesta es 200 con ese paciente

#### Scenario: Por apellido
- **GIVEN** (DADO) pacientes ficticios de A con apellidos `Ficticio` y `Figueroa`, y uno de B con apellido `Fideo`
- **WHEN** (CUANDO) se pide `GET /api/pacientes?q=fi`
- **THEN** (ENTONCES) la respuesta trae `Ficticio` y `Figueroa`, y no al paciente de B

#### Scenario: Búsqueda demasiado corta
- **WHEN** (CUANDO) se pide `GET /api/pacientes?q=f`
- **THEN** (ENTONCES) la respuesta es 400

### Requirement: Alta de paciente desde el consultorio
`POST /api/pacientes` SHALL dar de alta un paciente en el consultorio de la sesión (201) con las reglas de DNI y datos obligatorios de esta capacidad. Un DNI inválido o datos faltantes MUST responder 400; un DNI que ya existe en el consultorio, 409.

#### Scenario: DNI duplicado
- **GIVEN** (DADO) un paciente ficticio de A con DNI `22222222`
- **WHEN** (CUANDO) se pide `POST /api/pacientes` con DNI `22.222.222`
- **THEN** (ENTONCES) la respuesta es 409 y no se crea otro paciente

### Requirement: Ficha de contacto con turnos y ausencias
`GET /api/pacientes/{id}` SHALL devolver los datos de contacto del paciente, su DNI, sus turnos de todos los estados ordenados del más reciente al más antiguo (id, inicio con el desplazamiento del consultorio, prestación, estado, sobreturno) y `ausencias`, la cantidad de sus turnos `AUSENTE` (RN-AS-03). Un paciente inexistente o de otro consultorio MUST responder 404.

#### Scenario: Contador de ausencias
- **GIVEN** (DADO) un paciente ficticio con dos turnos `AUSENTE`, uno `ATENDIDO` y uno `CANCELADO`
- **WHEN** (CUANDO) se pide su ficha
- **THEN** (ENTONCES) la respuesta trae los cuatro turnos y `ausencias` igual a 2

#### Scenario: Paciente ajeno
- **WHEN** (CUANDO) la recepcionista de A pide la ficha de un paciente de B
- **THEN** (ENTONCES) la respuesta es 404

### Requirement: Edición de contacto desde el consultorio
`PUT /api/pacientes/{id}` SHALL modificar nombre, apellido, email, teléfono y fecha de nacimiento (200) con las reglas de esta capacidad; el DNI no se envía ni cambia. Datos inválidos MUST responder 400; un paciente inexistente o de otro consultorio, 404; un conflicto de concurrencia, 409.

#### Scenario: Corrige el teléfono
- **WHEN** (CUANDO) se envía `PUT` con un teléfono nuevo
- **THEN** (ENTONCES) la respuesta es 200 con el teléfono nuevo, el mismo DNI y una fila `PACIENTE_ACTUALIZADO` con el teléfono anterior
