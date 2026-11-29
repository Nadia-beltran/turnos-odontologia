# Proposal

## Why

Después de C-06 el odontólogo puede registrarse y entrar, pero su consultorio no tiene prestaciones, horarios, bloqueos ni reglas de reserva: sin esos datos no se puede calcular la disponibilidad (RN-AG-04) ni cargar turnos (C-10). C-08 es el siguiente eslabón del camino crítico y destraba C-09 (UI) y C-10 (turnos).

## What Changes

- Migración nueva `V6__configuracion.sql`: tablas `prestacion`, `horario_atencion` y `bloqueo`, y las columnas `anticipacion_minima_reserva_min`, `horizonte_reserva_dias` y `horas_recordatorio` en `consultorio`. Backfill de prestaciones sugeridas y horario por defecto para los consultorios que ya existan. `V6` no choca con `V5_1__auth_cuentas.sql` (Flyway ordena 5.1 antes que 6).
- `GET/PUT /api/consultorio`: datos (nombre, email de contacto, teléfono, dirección), slug con formato y unicidad (RN-AU-07) y reglas de reserva y recordatorio (US-014: `horas_recordatorio` de 25 h o más, RN-NO-02).
- `GET/PUT /api/consultorio/horarios`: reemplazo de la semana completa, varias franjas por día, sin superposición.
- `GET/POST/PUT/DELETE /api/prestaciones`: duración de 5 a 480 min en múltiplos de 5, `reservable_online`, nombre único por consultorio. `DELETE` desactiva (no borra), para no afectar turnos futuros.
- `GET/POST/DELETE /api/bloqueos`: el alta devuelve los turnos activos afectados sin cancelarlos (RN-AG-06). Como la tabla `turno` llega con C-10, en C-08 la lista sale siempre vacía a través de un puerto que C-10 implementa.
- Alta de consultorio: un listener de `ConsultorioRegistrado` crea las prestaciones sugeridas y el horario por defecto (lunes a viernes, 9 a 18) dentro de la misma transacción (RN-AU-01).
- Toda modificación queda en `auditoria` con el estado previo (RN-SG-02). Permisos según 03: el odontólogo edita todo; recepción lee la configuración y gestiona bloqueos.

## Capabilities

### New Capabilities
- `clinic-profile`: datos del consultorio, slug público y reglas de reserva y recordatorio, editables por el odontólogo.
- `opening-hours`: franjas semanales de atención del consultorio, sin superposición.
- `treatment-catalog`: prestaciones del consultorio con duración y reserva online.
- `schedule-blocks`: bloqueos y feriados, con aviso de turnos afectados.

### Modified Capabilities
- `account-registration`: el alta pasa a crear también las prestaciones sugeridas y el horario por defecto (antes quedaba diferido a C-08).

## Impact

- Código: `backend/src/main/java/ar/turnos/consultorio/` (entidades, repositorios, servicios, controllers, DTOs y listener del alta); `Consultorio` suma las columnas de reglas y métodos de edición.
- Base: `backend/src/main/resources/db/migration/V6__configuracion.sql`.
- API: endpoints nuevos bajo `/api/consultorio`, `/api/prestaciones` y `/api/bloqueos`, todos autenticados.
- Dependencias: ninguna nueva.
- Fuera de alcance: UI (C-09), cálculo de disponibilidad (C-11), cambio de zona horaria del consultorio, modo solo lectura de consultorios `SUSPENDIDO` (RN-MT-03, no hay enforcement global todavía) y la consulta real de turnos afectados (C-10).
