# Proposal

## Why

C-10 es la columna vertebral del núcleo de turnos (`CHANGES.md`, fase 4): C-11, C-12 y C-19 dependen de que existan `paciente`, `turno` y `token_gestion`. Hoy no hay ninguna de esas tablas. La garantía principal del producto, que un sillón no tenga dos turnos activos superpuestos aunque dos reservas lleguen al mismo tiempo (RN-AG-01, DD-04), tiene que estar en la base antes de que cualquier endpoint cree turnos.

## What Changes

- **Migración `V7__pacientes_turnos.sql`** (número reservado en `CHANGES.md`):
  - `paciente`: UNIQUE (`consultorio_id`, `dni`) (RN-PA-01), CHECK de DNI normalizado (RN-PA-02) e índice de búsqueda por apellido y nombre.
  - `turno`: estados, origen, sobreturno, `turno_origen_id`, cancelación, `version` y la restricción `EXCLUDE USING gist` de KB 04 (RN-AG-01), más `CHECK (fin > inicio)`.
  - `token_gestion`: solo `token_hash` (SHA-256), vencimiento, revocación y un único token vigente por turno.
- **Entidades** `Paciente` (`pacientes/`), `Turno` y `TokenGestion` (`turnos/`), todas sobre `BaseTenantEntity`. `Turno` y `Paciente` llevan `@Version`.
- **Máquina de estados** `TurnoEstado` con las transiciones de RN-TU-01 en el dominio. Las transiciones inválidas se rechazan. `ATENDIDO` y `AUSENTE` solo después del inicio, con corrección entre ambos.
- **Normalización de DNI** (RN-PA-02): solo dígitos, de 7 a 9.
- **`TokenService`**: tokens de 256 bits (más que los 128 de RN-SG-01), guardados solo como hash SHA-256, con vencimiento al inicio del turno y revocación.
- **Evento de dominio `TurnoLiberado`**: se publica cuando un turno pasa a `CANCELADO` o `REPROGRAMADO` (RN-TU-06). Lo consume C-17 después del commit.
- **Servicios de aplicación mínimos** (`PacienteService`, `TurnoService`): son el único punto por donde se crean y cambian pacientes y turnos. Cada acción queda auditada con `AuditService` (RN-SG-02), y el choque con la restricción de exclusión se traduce a un error de dominio. C-12, C-14 y C-15 los usan para sumar la API, los permisos, la regla de 24 h y los emails.
- **Turnos afectados por un bloqueo** (compromiso del handoff de C-08, ya fusionado): implementación real del puerto `TurnosAfectadosPorBloqueo` en `turnos/` y borrado de la implementación provisoria `SinTurnosAfectados`. Así `POST /api/bloqueos` lista los turnos activos que se superponen con el bloqueo, sin cancelarlos (RN-AG-06). No está en la letra de la ficha de C-10: lo incluyó el equipo como compromiso del change anterior, igual que C-06 cumplió los de C-04.
- **Tests con Testcontainers**: exclusión con y sin sobreturno, inserts concurrentes, transiciones, tokens, turnos afectados por un bloqueo y aislamiento entre consultorios. Siempre con datos ficticios.

### Fuera de C-10

- **Columna `turno_id` en `notificacion`** (KB 04 la modela, `V4` no la tiene): es de C-12, que encola los emails de turnos. No se incluye.

## Capabilities

### New Capabilities
- `patient-registry`: alta y modificación de pacientes por consultorio, con identidad por DNI normalizado y unicidad por consultorio.
- `appointment-lifecycle`: turnos sin solapamiento por sillón (salvo sobreturno), duración fijada al reservar, máquina de estados de RN-TU-01, reprogramación atómica, auditoría de cada acción, evento `TurnoLiberado` y turnos afectados por un bloqueo.
- `appointment-tokens`: tokens de gestión del turno (emisión, hash, vencimiento, revocación y resolución).

### Modified Capabilities
<!-- Ninguna. tenant-isolation ya exige filtro y asignación por el servidor para toda entidad de negocio, y las tres entidades nuevas la cumplen tal cual. audit-log y schema-migrations no cambian sus requisitos. schedule-blocks (C-08) todavía no está en openspec/specs porque C-08 no se archivó, y su requisito "Turnos afectados sin cancelación" no cambia: la lista estaba vacía solo "mientras no existan turnos". El comportamiento con turnos reales se especifica en appointment-lifecycle. -->

## Impact

- **Código nuevo** (zona de C-10):
  - `backend/src/main/java/ar/turnos/pacientes/`: `Paciente`, `PacienteRepository`, `Dni`, `PacienteService` y sus excepciones.
  - `backend/src/main/java/ar/turnos/turnos/`: `Turno`, `TurnoEstado`, `OrigenTurno`, `CanceladoPor`, `TurnoRepository`, `TurnoService`, `TurnoLiberado`, `TokenGestion`, `TokenGestionRepository`, `TokenService`, la implementación de `TurnosAfectadosPorBloqueo` y sus excepciones.
  - `backend/src/main/resources/db/migration/V7__pacientes_turnos.sql`.
  - Tests en `backend/src/test/java/ar/turnos/pacientes/` y `.../turnos/`.
- **Fuera de la zona, acotado**: se borra `backend/src/main/java/ar/turnos/consultorio/SinTurnosAfectados.java`, como pide el handoff de C-08. Si quedaran las dos implementaciones del puerto, el arranque fallaría.
- **Usa de C-08** (en `main`): la tabla `prestacion` de `V6` (FK `turno.prestacion_id`), `Prestacion.getDuracionMin()`, `PrestacionRepository`, `SillonRepository` y el puerto `TurnosAfectadosPorBloqueo`/`TurnoAfectado`.
- **No se toca**: `V1` a `V6`, `shared/tenancy`, `auditoria/`, `notificaciones/` ni el resto de `consultorio/`.
- **Sin endpoints nuevos** y sin dependencias nuevas.
- **Desbloquea**: C-11 (turnos activos para la disponibilidad), C-12 (API de turnos y pacientes) y C-19 (FK de la ficha clínica a `paciente` y a `turno`).
