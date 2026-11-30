# clinic-reports Specification

## Purpose

TBD - created by archiving change c-21-reportes-auditoria-exportacion-api. Update Purpose after archive.

## Requirements

### Requirement: Reporte de ausentismo por período
El sistema SHALL devolver, para el consultorio de la sesión y un rango `desde`–`hasta` de fechas locales inclusivas (zona del consultorio, como máximo 366 días), los turnos con inicio en el rango: `atendidos`, `ausentes`, `tasaAusentismo` = ausentes / (atendidos + ausentes) (RN-AS-02, nula si el denominador es cero), `cancelados` por actor (`paciente`, `consultorio`, `sistema`), `liberados` (horarios ofrecidos a la lista de espera) y `reasignados` (ofertas tomadas). Los cancelados, reprogramados y pendientes de registrar MUST NOT contar en la tasa.

#### Scenario: Tasa con datos de prueba
- **GIVEN** (DADO) en diciembre 3 turnos `ATENDIDO`, 1 `AUSENTE`, 2 `CANCELADO` por paciente, 1 por consultorio, 1 `RESERVADO` pasado sin marcar, y 2 ofertas de lista de espera de las que 1 fue tomada
- **WHEN** (CUANDO) el odontólogo pide el reporte del 2026-12-01 al 2026-12-31
- **THEN** (ENTONCES) la respuesta trae atendidos 3, ausentes 1, tasa 0.25, cancelados paciente 2, consultorio 1, sistema 0, liberados 2 y reasignados 1

#### Scenario: Sin turnos vencidos
- **WHEN** (CUANDO) el período no tiene turnos atendidos ni ausentes
- **THEN** (ENTONCES) la tasa es nula y los contadores son cero

#### Scenario: Turnos de otro consultorio o fuera del rango
- **GIVEN** (DADO) un turno `AUSENTE` de otro consultorio y uno propio del 2026-11-30 a las 23:30 en la zona del consultorio
- **WHEN** (CUANDO) se pide diciembre
- **THEN** (ENTONCES) ninguno de los dos cuenta

#### Scenario: Rango inválido
- **WHEN** (CUANDO) `hasta` es anterior a `desde` o el rango supera 366 días
- **THEN** (ENTONCES) la API responde 400

### Requirement: Consulta de la auditoría por rango
El sistema SHALL devolver las filas de `auditoria` del consultorio de la sesión con fecha dentro del rango local inclusivo `desde`–`hasta` (como máximo 92 días), de la más nueva a la más vieja, con fecha, tipo de actor, email del usuario si lo hay, acción, entidad, id de la entidad, detalle e IP. MUST NOT incluir filas de otros consultorios ni filas sin consultorio.

#### Scenario: Auditoría propia en el rango
- **GIVEN** (DADO) acciones auditadas del consultorio A y del consultorio B en diciembre
- **WHEN** (CUANDO) el odontólogo de A consulta diciembre
- **THEN** (ENTONCES) recibe solo las de A, ordenadas de la más nueva a la más vieja, con el email de quien las hizo

#### Scenario: Rango demasiado largo
- **WHEN** (CUANDO) el rango supera 92 días
- **THEN** (ENTONCES) la API responde 400

### Requirement: Exportación completa del consultorio
El sistema SHALL devolver un ZIP (`application/zip`, como adjunto) con `pacientes.json`, `turnos.json`, `odontograma.json`, `evoluciones.json` y `auditoria.json`, cada uno con todas las filas del consultorio de la sesión y solo de él. La exportación MUST funcionar con el consultorio `SUSPENDIDO` y MUST quedar auditada como `EXPORTACION` sin datos de pacientes en el detalle (RN-SG-04, RN-SG-06).

#### Scenario: Contenido y aislamiento
- **GIVEN** (DADO) el consultorio A con un paciente, un turno, un registro de odontograma y una evolución, y el consultorio B con los suyos
- **WHEN** (CUANDO) el odontólogo de A exporta
- **THEN** (ENTONCES) el ZIP tiene los cinco archivos, cada uno con las filas de A y ninguna de B, y se audita `EXPORTACION`

#### Scenario: Consultorio suspendido
- **GIVEN** (DADO) el consultorio A `SUSPENDIDO`
- **WHEN** (CUANDO) su odontólogo exporta
- **THEN** (ENTONCES) la API responde 200 con el ZIP

### Requirement: Acceso solo del odontólogo
Los endpoints de reportes, auditoría y exportación SHALL responder 401 sin sesión y 403 a `RECEPCION` y `ADMIN_SAAS`.

#### Scenario: Recepción
- **WHEN** (CUANDO) un usuario `RECEPCION` pide la exportación
- **THEN** (ENTONCES) la API responde 403 y no se audita nada
