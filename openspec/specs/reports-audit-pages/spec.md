# reports-audit-pages Specification

## Purpose

Define la pantalla del panel con la que el odontólogo ve sus indicadores de ausentismo y turnos recuperados por período, consulta la auditoría y descarga la exportación de sus datos.

## Requirements

### Requirement: Período del reporte
La sección `/panel/reportes` SHALL mostrar los campos "Desde" y "Hasta", con el mes en curso (zona del consultorio) por defecto, y reflejar el período en la URL (`?desde=AAAA-MM-DD&hasta=AAAA-MM-DD`). Un período con "hasta" anterior a "desde", o de más de 92 días, MUST NOT consultar la API y SHALL mostrar un aviso.

#### Scenario: Mes en curso por defecto
- **WHEN** se abre `/panel/reportes` el 15/11/2030
- **THEN** se piden `GET /api/reportes/ausentismo?desde=2030-11-01&hasta=2030-11-30` y `GET /api/auditoria?desde=2030-11-01&hasta=2030-11-30`

#### Scenario: Período inválido
- **WHEN** se aplica un "hasta" anterior al "desde"
- **THEN** no se consulta la API y se muestra "Revisá el período"

### Requirement: Indicadores
La pantalla SHALL mostrar tasa de ausentismo, atendidos, ausentes, horarios liberados, recuperados por lista de espera (`reasignados`) y cancelados por origen. Si `tasaAusentismo` es nula SHALL mostrar "Sin datos", no 0 %.

#### Scenario: Con turnos vencidos
- **WHEN** la API responde `tasaAusentismo` 0.08, `liberados` 11 y `reasignados` 7
- **THEN** se muestra "8 %", "11" horarios liberados y "7" recuperados

#### Scenario: Sin turnos vencidos
- **WHEN** `tasaAusentismo` es `null`
- **THEN** la tasa dice "Sin datos"

### Requirement: Tabla de auditoría
La pantalla SHALL listar fecha y hora (zona del consultorio), actor, acción, entidad e IP de cada registro, y un estado vacío si no hay registros. Un registro sin usuario SHALL mostrar el tipo de actor; el texto se inserta sin HTML.

#### Scenario: Registros del período
- **WHEN** la API devuelve un registro del actor `SISTEMA` sin `usuarioEmail`
- **THEN** la fila muestra "Sistema" como actor y "—" si no hay IP

#### Scenario: Sin registros
- **WHEN** la API devuelve una lista vacía
- **THEN** se muestra "Sin registros en este período"

### Requirement: Errores y exportación
Si una de las consultas falla, la pantalla SHALL mostrar el mensaje de la API con "Reintentar". El botón "Descargar exportación" SHALL apuntar a `/api/exportacion` como descarga.

#### Scenario: Falla de la API
- **WHEN** `GET /api/reportes/ausentismo` responde 500
- **THEN** se muestra "No pudimos cargar los indicadores" con "Reintentar"

#### Scenario: Exportar
- **WHEN** se abre la pantalla
- **THEN** existe un enlace "Descargar exportación (.zip)" con `href="/api/exportacion"` y `download`
