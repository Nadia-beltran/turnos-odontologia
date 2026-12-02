# clinical-record-pages Specification

## Purpose

Define la pantalla con la que el odontólogo registra el odontograma, consulta el historial por pieza y escribe evoluciones desde la ficha del paciente.

## Requirements

### Requirement: Acceso a la ficha clínica
La ficha del paciente SHALL mostrar la sección "Ficha clínica" solo al rol `ODONTOLOGO` y MUST NOT pedir odontograma ni evoluciones para otros roles (RN-CL-02). La sección SHALL leerse recién cuando el odontólogo la abre, y abierta SHALL reflejarse en la URL (`clinica=1`).

#### Scenario: Recepción
- **WHEN** un usuario `RECEPCION` abre `/panel/pacientes?id=pa1`
- **THEN** no ve "Ficha clínica" y no se llama a `/odontograma` ni a `/evoluciones`

#### Scenario: Apertura a pedido
- **WHEN** el odontólogo elige "Abrir ficha clínica"
- **THEN** se piden `GET /api/pacientes/pa1/odontograma` y `/evoluciones` una vez y la URL pasa a `?id=pa1&clinica=1`

### Requirement: Odontograma por dentición
El odontograma SHALL mostrar la dentición permanente (32 piezas), la temporaria (20) o la mixta, con la sugerida por la edad como inicial (RN-CL-03). SHALL avisar cuando la dentición elegida oculta piezas con registros, y SHALL incluir una leyenda y la marca de catálogo provisorio (PA-05).

#### Scenario: Cambio a temporaria
- **GIVEN** un adulto con un registro en la pieza 16
- **WHEN** se elige "Temporaria"
- **THEN** se ven 20 piezas y el aviso menciona la pieza 16

### Requirement: Registro por pieza y cara
Elegir una pieza (con clic en una cara o por teclado) SHALL mostrar sus estados vigentes, un formulario de cara, estado, situación y nota, y su historial. Guardar SHALL enviar `POST …/odontograma/registros` y actualizar el dibujo sin volver a leer la ficha. Si se marca la corrección, SHALL enviar `reemplazaId` con el vigente de esa cara, y el historial SHALL mostrar el anterior como corregido. MUST NOT existir acciones de editar ni borrar (RN-CL-01).

#### Scenario: Corrección
- **GIVEN** la pieza 16 mesial con vigente `r1`
- **WHEN** se elige Obturado, se marca "Corrige el registro vigente" y se guarda
- **THEN** el cuerpo lleva `reemplazaId: "r1"` y el historial muestra "Corrección" y "Corregido"

### Requirement: Teclado
La grilla SHALL ser una sola parada de Tab; las flechas, Inicio y Fin SHALL mover el foco entre piezas, y cada pieza SHALL tener un nombre accesible con su estado vigente.

#### Scenario: Flechas
- **WHEN** con el foco en la 18 se pulsa flecha derecha y después flecha abajo
- **THEN** el foco pasa a la 17 y después a la 47

### Requirement: Evoluciones
Se SHALL poder escribir una evolución (1 a 5000 caracteres) asociada opcionalmente a un turno del paciente que ya empezó, y rectificar una nota no rectificada creando otra con `rectificaId`. La original SHALL quedar visible y marcada como rectificada.

#### Scenario: Rectificación
- **WHEN** se rectifica la nota `e1` con un texto distinto
- **THEN** se envía `rectificaId: "e1"`, la original se marca "Rectificada" y deja de ofrecer "Rectificar"
