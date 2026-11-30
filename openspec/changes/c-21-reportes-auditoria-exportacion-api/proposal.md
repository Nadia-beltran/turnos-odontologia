# Proposal

## Why

El objetivo del producto es bajar el ausentismo (01 §Métricas de éxito), pero hoy el odontólogo no puede medirlo: C-12 registra la asistencia y C-17 reasigna horarios liberados, y no hay dónde ver los números. Tampoco puede consultar la auditoría que ya se graba desde C-04 (RN-SG-02) ni llevarse sus datos (RN-SG-04, US-072). C-21 expone esas tres lecturas por API y desbloquea C-22 (pantallas).

## What Changes

- `GET /api/reportes/ausentismo?desde=&hasta=`: atendidos, ausentes, tasa de ausentismo (RN-AS-02), cancelados por actor (paciente, consultorio, sistema), horarios liberados ofrecidos a la lista de espera y reasignados (US-070).
- `GET /api/auditoria?desde=&hasta=`: filas de auditoría del consultorio en el rango, de la más nueva a la más vieja, con el email del usuario cuando lo hay (US-071).
- `GET /api/exportacion`: ZIP con un JSON por entidad (`pacientes`, `turnos`, `odontograma`, `evoluciones`, `auditoria`), solo del consultorio de la sesión, disponible aunque el consultorio esté suspendido, y auditado como `EXPORTACION` (RN-SG-04, US-072).
- Los tres endpoints son solo para `ODONTOLOGO` (03 §matriz de permisos).
- Sin migraciones: todo se lee de tablas existentes.

Fuera de scope: pantallas (C-22), exportación en CSV, exportación de configuración y lista de espera (no la pide RN-SG-04), paginación de la auditoría, métricas agregadas del `ADMIN_SAAS` (ya en C-23).

## Capabilities

### New Capabilities
- `clinic-reports`: reporte de ausentismo, consulta de auditoría y exportación de datos del consultorio.

### Modified Capabilities
- Ninguna.

## Impact

- Código: `backend/src/main/java/ar/turnos/reportes/` (nuevo contenido) y `backend/src/main/java/ar/turnos/auditoria/` (consulta).
- Governance ALTO: la exportación saca todos los datos de pacientes y la ficha clínica del sistema; el aislamiento por consultorio es el riesgo principal y tiene test propio.
