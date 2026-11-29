# Design

## Context

La motivación está en `proposal.md` y el comportamiento en las tres specs. Lo que condiciona el enfoque:

- **Tenancy (C-04)**: `BaseTenantEntity` (`@MappedSuperclass`) aporta solo `consultorio_id`, el filtro `tenant` (`autoEnabled`, `applyToLoadByKey`) y las guardas `@PrePersist`/`@PreUpdate`/`@PreRemove`. Cada entidad declara su `@Id` con `@UuidGenerator` y sus `created_at`/`updated_at`, como `Sillon`. El filtro no se aplica a SQL nativo: toda consulta nativa incluye `consultorio_id = :consultorioId`. `comoSistema(` se revisa en cada PR.
- **Auditoría (C-04)**: `AuditService.registrar(accion, entidad, entidadId, datos)` se une a la transacción de quien llama, guarda `datos` como JSON y solo loguea la acción y el id. El actor sale de `ActorAuditoriaProvider` (C-06: `USUARIO` con sesión, `SISTEMA` sin ella).
- **Tokens (C-06)**: `TokenCuentaService` ya resolvió el patrón: 32 bytes de `SecureRandom` en Base64 URL, `HexFormat` del SHA-256, consumo condicional por `UPDATE … WHERE`. Hay un bean `Clock` (`NotificacionesConfig`).
- **C-08 en `main`** (merge `ec6fa8b`; su código es idéntico al commit `fcfa661` de la rama, sin cambios en la revisión): `V6__configuracion.sql` crea la tabla `prestacion` (`duracion_min`, `activa`) y la entidad `Prestacion` (`getDuracionMin()`). `PrestacionRepository` y `SillonRepository` son `JpaRepository` sin consultas propias para C-10. Deja el puerto `TurnosAfectadosPorBloqueo` (`List<TurnoAfectado> buscar(Instant inicio, Instant fin)`, `TurnoAfectado(id, inicio, paciente, prestacion)`) con la implementación provisoria `SinTurnosAfectados`, que `BloqueoService.crear` llama con el rango ya convertido a UTC. Convenciones de su handoff: instantes en UTC, id ajeno → 404, UNIQUE → 409. El change de C-08 todavía no está archivado (`schedule-blocks` no figura en `openspec/specs`).
- **Migraciones en `main`**: `V1` a `V6`. **`V7` es de C-10**, `V8` de C-17 y `V9` de C-19.
- `ddl-auto: validate`: las entidades tienen que coincidir exactamente con `V7`.

## Goals / Non-Goals

**Goals:**
- La garantía contra solapamientos vive en la base (DD-04), no en el código.
- Un único punto de entrada para crear y cambiar pacientes y turnos, que audita y avisa siempre, para que C-12, C-14 y C-15 no puedan olvidarse.
- C-11 puede leer turnos activos por rango sin conocer la máquina de estados.

**Non-Goals:**
- Endpoints, DTOs y permisos por rol (C-12, C-14 y C-15).
- Quién puede hacer cada transición y cuándo: la regla de 24 h del paciente (RN-TU-03) es de C-15; "antes del inicio" para el consultorio (RN-TU-04) y "solo el consultorio carga sobreturnos" (RN-AG-02) son de C-12 y C-14. El dominio de C-10 solo controla el grafo de estados y la condición temporal de la asistencia, que están en la tabla de RN-TU-01.
- Emails (C-12, C-14 y C-15) y la columna `notificacion.turno_id`.
- Reglas de reserva online: apellido coincidente (RN-RE-04), límite de 2 turnos (RN-RE-03) y disponibilidad (C-11).
- El listener de `TurnoLiberado` (C-17).
- Recordatorios (`recordatorio_enviado_at` existe en la tabla, pero lo escribe C-15).

## Decisions

### D1 — Migración `V7__pacientes_turnos.sql`
Mismas convenciones que `V2` a `V6`: `varchar` + `CHECK (col IN (…))` en lugar de tipos `ENUM`, UUID generados por la aplicación, `created_at` y `updated_at` NOT NULL DEFAULT `now()`.

- **`paciente`**: columnas de KB 04, `version integer NOT NULL DEFAULT 0`, `CHECK (dni ~ '^[0-9]{7,9}$')` (RN-PA-02 también en la base), `UNIQUE (consultorio_id, dni)` con nombre `paciente_consultorio_dni_key` (sirve además de índice por consultorio) e índice `(consultorio_id, apellido, nombre)`.
- **`turno`**: columnas de KB 04 con FK a `consultorio`, `sillon`, `paciente`, `prestacion` y `turno` (`turno_origen_id`), y además:
  - `CHECK (fin > inicio)`: sin él, un rango vacío (`fin = inicio`) nunca se superpone y escaparía a la exclusión.
  - `CHECK ((cancelado_por IS NULL) = (cancelado_at IS NULL))`.
  - La restricción `turno_sin_solapamiento` copiada de KB 04 (`EXCLUDE USING gist (sillon_id WITH =, tstzrange(inicio, fin, '[)') WITH &&) WHERE (estado IN ('RESERVADO','CONFIRMADO','ATENDIDO','AUSENTE') AND NOT es_sobreturno)`). `btree_gist` ya está desde `V1`, así que no se repite el `CREATE EXTENSION`.
  - Índices `(consultorio_id, inicio)` y `(paciente_id, inicio)` de KB 04.
- **`token_gestion`**: `id`, **`consultorio_id`** (ver D4), `turno_id`, `token_hash char(64) NOT NULL UNIQUE`, `expira_at`, `revocado_at`, `created_at`, e índice único parcial `token_gestion_vigente_idx ON (turno_id) WHERE revocado_at IS NULL` ("un token activo por turno", KB 04).
- **No se toca** ninguna migración anterior. `V7` asume `V6` (FK a `prestacion`).

### D2 — Entidades y paquetes
- `ar.turnos.pacientes`: `Paciente extends BaseTenantEntity` con `@Version`. El DNI se asigna solo en el constructor (sin *setter*), con `updatable = false`.
- `ar.turnos.turnos`: `Turno extends BaseTenantEntity` con `@Version`, enums `TurnoEstado`, `OrigenTurno`, `CanceladoPor` (`@Enumerated(STRING)`); `TokenGestion extends BaseTenantEntity`.
- **Relaciones como ids, no como `@ManyToOne`**: `Turno` guarda `sillonId`, `pacienteId`, `prestacionId` y `turnoOrigenId` como `UUID`. KB 08 prohíbe que un módulo use repositorios de otro, y un `@ManyToOne` a `Prestacion` acoplaría el mapeo de `turnos` a la entidad de C-08. El servicio carga lo que necesita por el filtro de tenant (D5).
- **`@Version` en `Paciente`**: KB 04 lo pide solo para tablas con concurrencia crítica, y la ficha dice "entidades con `@Version`". Se suma a `Paciente` porque C-14 (RN-RE-04) y C-12 actualizan su contacto en paralelo. `TokenGestion` no lo lleva: la revocación es un `UPDATE` condicional.
- **Alternativa descartada**: FK compuestas `(id, consultorio_id)` para garantizar en la base que paciente, prestación y sillón son del mismo consultorio que el turno. Obliga a agregar `UNIQUE (id, consultorio_id)` en tablas de C-04 y C-08. El servicio ya los carga por el filtro, que vuelve invisibles los ajenos.

### D3 — Máquina de estados en el dominio
- `TurnoEstado` declara sus destinos válidos (`puedePasarA(destino)`), con la tabla de RN-TU-01. `CANCELADO` y `REPROGRAMADO` no tienen salida.
- `Turno` expone los cambios como métodos: `confirmar()`, `cancelar(CanceladoPor, Instant ahora)`, `marcarReprogramado()`, `registrarAsistencia(TurnoEstado, Instant ahora)` y `corregirAsistencia(TurnoEstado)`. Una transición inválida lanza `TransicionInvalidaException` sin tocar el estado. El estado no tiene *setter*.
- **Asistencia**: permitida si `!ahora.isBefore(inicio)`. RN-TU-01 dice "después de la hora de inicio"; se toma el instante de inicio como incluido (spec, escenario "Asistencia en el instante de inicio"; ver pregunta abierta 4).
- **Confirmación idempotente** (RN-EX-01): `confirmar()` sobre `CONFIRMADO` devuelve `false` y no cambia nada; el servicio no audita. El resto de las repeticiones (cancelar un `CANCELADO`) se rechaza: la idempotencia "ante reintentos del mismo token" de cancelar la resuelve C-15 en su capa (pregunta abierta 3).
- `ahora` llega desde el `Clock` inyectado en el servicio, así los tests de borde no dependen del reloj real.
- **Test unitario** de la tabla completa (estado × destino) sin Spring.

### D4 — `token_gestion` con `consultorio_id` y filtro de tenant
- KB 04 modela `token_gestion` sin `consultorio_id`. Se agrega porque KB 04 §Convenciones exige `consultorio_id` en toda tabla de negocio, la consigna de la ficha es que las entidades nuevas extiendan `BaseTenantEntity`, y el handoff de C-04 ya prevé que C-15 busque el token por hash con `comoSistema`. Queda como corrección a la KB 04.
- **Diferencia con `TokenCuenta` de C-06**, que no lleva filtro: aquel es soporte de identidad sin consultorio para `ADMIN_SAAS`; un token de gestión siempre pertenece a un turno de un consultorio.

### D5 — `TokenService`
En `ar.turnos.turnos`:
- `emitir(UUID turnoId)` → token en claro. Carga el turno por el filtro, genera 32 bytes de `SecureRandom` (256 bits, como C-06) en Base64 URL sin relleno, guarda el SHA-256 en hexadecimal con `expira_at = turno.inicio`. Si ya hay uno vigente, el índice parcial lo rechaza y se traduce a `TokenVigenteExistenteException`.
- `revocar(UUID turnoId)`: `UPDATE token_gestion SET revocado_at = :ahora WHERE turno_id = :id AND revocado_at IS NULL` en JPQL (el filtro de tenant sí se aplica al UPDATE masivo en JPQL, verificado en C-04). Antes carga el turno por el filtro para que un id ajeno falle como inexistente.
- `resolver(String token)` → `TokenResuelto(turnoId, consultorioId)`. **Único `comoSistema(` de C-10**: busca por hash sin consultorio, porque todavía no se conoce (RN-MT-02). Distingue `inexistente`, `revocado` y `vencido` (`!ahora.isBefore(expira_at)`) con una excepción y un motivo. Quien llama (C-15) sigue con `TenantContext.ejecutarCon(consultorioId, …)`.
- **Hash**: se reutiliza `TokenCuentaService.hash` en lugar de duplicarlo, si su paquete lo permite. Si no, se mueve a un helper de `shared` en una tarea propia del apply.
- **Token en claro**: solo como valor de retorno. No se loguea, no va a `auditoria` y no se guarda. Quien lo emite (C-12, C-14) lo pone en el payload del email, con el mismo riesgo aceptado en C-06 (pregunta abierta 3 de C-06).

### D6 — Servicios de aplicación con auditoría
`PacienteService` (`pacientes/`) y `TurnoService` (`turnos/`), `@Transactional`, son el único punto que crea y modifica estas entidades. Cada operación audita con `AuditService` dentro de la misma transacción:

| Operación | Acción de auditoría | `datos` |
|---|---|---|
| `PacienteService.alta` | `PACIENTE_CREADO` | ninguno |
| `PacienteService.actualizarContacto` | `PACIENTE_ACTUALIZADO` | valores previos de los campos que cambian |
| `TurnoService.crear` | `TURNO_CREADO` | `origen`, `esSobreturno` |
| `confirmar` | `TURNO_CONFIRMADO` | estado previo |
| `cancelar` | `TURNO_CANCELADO` | estado previo, `canceladoPor` |
| `reprogramar` | `TURNO_REPROGRAMADO` (sobre el original) | estado previo, id del turno nuevo |
| `registrarAsistencia` | `TURNO_ASISTENCIA_REGISTRADA` | estado previo |
| `corregirAsistencia` | `TURNO_ASISTENCIA_CORREGIDA` | estado previo |

- **El DNI no va en `datos`**: no cambia nunca y el id alcanza. El email y el teléfono previos sí, porque RN-SG-02 pide el estado previo. Sigue abierta la pregunta 1 del handoff de C-04 (datos personales en `auditoria.datos`).
- **Logs**: solo ids y nombres de acción. Un test con `OutputCaptureExtension` verifica que el DNI, el email, el teléfono y el token ficticios no aparecen.
- **`crear(pacienteId, prestacionId, inicio, origen, esSobreturno)`**: carga paciente y prestación por el filtro (ajenos o inexistentes → `PacienteNoEncontradoException` / `PrestacionNoEncontradaException`), toma el único sillón del consultorio con `SillonRepository`, calcula `fin = inicio + duracionMin` y persiste con `flush()` para que la exclusión salte dentro del método.
- **Lectura de `prestacion` y `sillon`**: KB 08 pide usar otros módulos por sus servicios de `application/`. C-08 no publica un servicio de lectura de una prestación por id, y el paquete `consultorio` hoy es plano. Se usan `PrestacionRepository` y `SillonRepository` en modo solo lectura y se deja como pregunta abierta 5.
- **`reprogramar(turnoId, nuevoInicio)`**: en una transacción: marca el original `REPROGRAMADO` y hace `flush()` **antes** de insertar el nuevo, para que el horario propio no choque consigo mismo (spec "Corrimiento dentro del propio horario"); crea el nuevo con el mismo paciente, prestación (duración actual), origen y `turno_origen_id`, sin sobreturno; revoca el token del original y emite uno nuevo (RN-TU-07). Devuelve el turno nuevo y el token en claro. Si el insert choca, la excepción revierte todo, incluido el cambio del original.
- **Alternativa descartada**: dejar los servicios para C-12. Cada ficha (C-12, C-14, C-15, C-17) tendría que repetir auditoría, publicación del evento y traducción de la exclusión, y bastaría un olvido para perder un registro o una oferta de lista de espera.

### D7 — Traducción de la restricción de exclusión
- `TurnoService` atrapa la `DataIntegrityViolationException` del `flush()` y, si la causa es la restricción `turno_sin_solapamiento` (SQLState `23P01`, `exclusion_violation`, y el nombre de la restricción), lanza `HorarioOcupadoException`. Cualquier otra violación se propaga sin traducir.
- La transacción queda marcada para *rollback*: quien llame y quiera reintentar (por ejemplo, ofrecer sobreturno en C-12) lo hace en una transacción nueva.
- **Serialización por sillón (decisión del 2026-11-29)**: el test de concurrencia (4.2) mostró que, con dos altas simultáneas del mismo horario, PostgreSQL a veces resuelve la carrera con un **deadlock (`40P01`, "while checking exclusion constraint")** en lugar de `23P01`: dos transacciones insertan la misma tupla y cada una espera a la otra. La garantía se mantiene (solo una se confirma), pero la perdedora no llegaba a `HorarioOcupadoException`. Por eso `TurnoService.insertar` toma, antes del insert, un `SELECT … FOR UPDATE` sobre la fila del `sillon` del consultorio (`LockModeType.PESSIMISTIC_WRITE` vía `EntityManager`, filtrado por tenant). Se eligió sobre `pg_advisory_xact_lock` porque respeta el filtro de tenant sin SQL nativo, no necesita derivar una clave numérica del UUID y no toca el código de C-08. El lock solo ordena la carrera: la exclusión sigue siendo la garantía real (DD-04) y se mantiene la traducción de `23P01`. Lo usan `crear` y `reprogramar`, y lo usará C-14. Costo: las altas del mismo sillón se serializan durante la transacción (aceptable con un sillón por consultorio).
- **Validación previa en el servicio**: RN-AG-01 menciona "además de la validación previa en el servicio". Esa validación es la disponibilidad de C-11 y la oferta de sobreturno de C-12. C-10 se apoya solo en la base, que es la única garantía ante carreras (DD-04).

### D8 — Evento `TurnoLiberado`
- `record TurnoLiberado(UUID consultorioId, UUID turnoId, UUID sillonId, UUID pacienteId, UUID prestacionId, Instant inicio, Instant fin, boolean esSobreturno, TurnoEstado motivo)` en `ar.turnos.turnos`. Trae lo que RN-LE-02 necesita (horario, prestación liberada, paciente que lo liberó) sin que C-17 tenga que releer el turno.
- `TurnoService.cancelar` y `reprogramar` lo publican con `ApplicationEventPublisher` dentro de la transacción. C-17 lo escucha con `@TransactionalEventListener(AFTER_COMMIT)` (KB 08). `turnos` no conoce a `listaespera`.
- **Sobreturnos**: RN-TU-06 dice "todo turno", así que se publica también para un sobreturno, con `esSobreturno` para que C-17 decida si ofrece el horario (pregunta abierta 6).
- **Test**: un `@TransactionalEventListener(AFTER_COMMIT)` solo de test registra lo que recibe; con transacción revertida no recibe nada.
- **Alternativa descartada**: `AbstractAggregateRoot`/`@DomainEvents` de Spring Data. Solo publica al llamar a `save()`, y un cambio sobre una entidad administrada sin `save()` se perdería en silencio.

### D9 — Normalización de DNI
- `Dni.normalizar(String)` (`pacientes/`): quita puntos, espacios y guiones; si queda otro carácter o el largo no está entre 7 y 9, lanza `DniInvalidoException`. **No** descarta letras: convertir un documento extranjero en un DNI argentino por accidente sería peor que rechazarlo (PA-06 sigue abierta).
- Lo usan el alta y `PacienteService.buscarPorDni` (que C-12 y C-14 necesitan para RN-RE-04).
- El alta con un DNI repetido se traduce de la UNIQUE `paciente_consultorio_dni_key` a `DniDuplicadoException`, con el mismo mecanismo de D7.

### D10 — Lectura para C-11 y C-12
`TurnoRepository` expone `activosEntre(Instant desde, Instant hasta)` (JPQL, filtrado por tenant) con los estados activos de RN-AG-01. C-11 lo usa vía un método de `TurnoService` (`turnosActivosEntre`), para no saltar la regla de módulos de KB 08. No se suma ningún endpoint.

### D11 — Turnos afectados por un bloqueo (puerto de C-08)
- `TurnosAfectadosPorBloqueoJpa` en `ar.turnos.turnos` implementa `ar.turnos.consultorio.TurnosAfectadosPorBloqueo` (dependencia `turnos` → `consultorio`, la dirección que fijó C-08 en su design D6). En el mismo commit se **borra** `SinTurnosAfectados`: con dos beans del puerto, la inyección en `BloqueoService` falla al arrancar.
- Consulta JPQL en `TurnoRepository` con *join* por id a `Paciente` y `Prestacion` y proyección al record `TurnoAfectado`: `paciente` = `nombre || ' ' || apellido`, `prestacion` = nombre de la prestación. Mismos estados activos que `activosEntre` (D10), sobreturnos incluidos, rango semiabierto (`t.inicio < :fin and t.fin > :inicio`), orden por inicio. El filtro de tenant se aplica a las tres entidades de la consulta, así que no hace falta pasar el consultorio.
- **Por qué los sobreturnos**: RN-AG-06 habla de "turnos activos" y la restricción de exclusión es la que los deja afuera, no la definición de activo (RN-AG-01).
- **Sin DNI ni contacto**: `TurnoAfectado` de C-08 ya los excluye (RN-SG-06). El nombre del paciente es lo mínimo para que el consultorio decida qué hacer con el turno.
- **Alternativa descartada**: devolver solo ids y que el frontend pida cada turno. `TurnoAfectado` ya está fijado por C-08 y C-09 lo consume tal cual.
- **Test**: por la API real (`POST /api/bloqueos`, base `AbstractConfiguracionApiTest` de C-08) con los escenarios de la spec. Así se prueba el bean que inyecta `BloqueoService`, no solo la consulta.

### D12 — Tests
Todos sobre PostgreSQL real (`AbstractIntegrationTest`/`AbstractTenantIsolationTest`), con datos evidentemente ficticios: DNI `11111111` a `99999999`, teléfonos `+54 11 0000-00NN`, emails `@example.com`, nombres `Paciente Ficticio`.

- **Esquema**: `V7` aplicada, CHECK de DNI, UNIQUE, `fin > inicio`, exclusión por SQL directo y el índice parcial de tokens.
- **Exclusión**: superpuesto, contiguo, cancelado que libera, `AUSENTE` que ocupa, sobreturno sobre activo, común sobre sobreturno, dos consultorios en el mismo horario.
- **Concurrencia de altas**: dos hilos con un `CountDownLatch` que arrancan juntos, cada uno con su transacción y su `TenantContext`. Se espera exactamente un éxito y un `HorarioOcupadoException`, y se repite 20 veces para que no pase por suerte de orden.
- **Concurrencia de transiciones**: dos transacciones que leen el mismo turno; la segunda en confirmar recibe `ObjectOptimisticLockingFailureException`.
- **Aislamiento**: `PacienteAislamientoIntegrationTest`, `TurnoAislamientoIntegrationTest` y `TokenGestionAislamientoIntegrationTest extends AbstractTenantIsolationTest`, con los casos del handoff de C-04 (listado propio, id ajeno, alta en A, alta con consultorio ajeno, modificación ajena, consulta sin contexto). `AbstractTenantIsolationTest` crea los consultorios por JDBC sin sillón ni prestaciones, así que cada test los inserta por JDBC.

## Risks / Trade-offs

- [**Dos implementaciones del puerto `TurnosAfectadosPorBloqueo`**: si se agrega la nueva sin borrar `SinTurnosAfectados`, el arranque falla] → se borran en el mismo commit (D11), y el test por la API real lo detecta.
- [**Archivo de C-08 todavía pendiente**: `schedule-blocks` no está en `openspec/specs` y su requisito dice "Mientras no existan turnos en el sistema, la lista SHALL estar vacía"] → no se contradice con C-10 (con turnos, la lista se llena), así que no hace falta un delta MODIFIED. El comportamiento con turnos queda en `appointment-lifecycle`.
- [**Token en claro en el payload del outbox**] → mismo riesgo y mitigación que C-06 (vencimiento al inicio del turno, revocación, sin logs del payload).
- [**Un `flush()` fallido deja la sesión inutilizable**] → `HorarioOcupadoException` siempre termina la transacción; se documenta en el Javadoc del servicio para C-12.
- [**`auditoria.datos` con email y teléfono previos**] → pregunta 1 del handoff de C-04, todavía abierta; nunca se loguea.
- [**Mismo paciente con dos turnos superpuestos en sillones distintos**] → no aplica en v1 (un sillón, DD-05).

## Migration Plan

- `V7` es aditiva sobre `V6`: no hay filas previas de `paciente`, `turno` ni `token_gestion`.
- Sin variables de entorno nuevas.
- Rollback antes del merge: descartar la rama. Después del merge, `V7` no se edita: se corrige con una migración nueva.

## Open Questions

Ninguna bloquea la especificación. Cada una tiene un valor por defecto aplicado y marcado para revisión antes del apply. Las que no están en la KB **no** se tratan como reglas aprobadas.

1. ~~**Puerto `TurnosAfectadosPorBloqueo` de C-08**~~ **Resuelta (2026-11-28, decisión del equipo)**: se incluye en C-10 como compromiso del handoff de C-08 (D11, spec "Turnos afectados por un bloqueo"). Se conserva el número para no renumerar las demás.
2. **`consultorio_id` en `token_gestion`**: KB 04 no lo tiene. *Por defecto*: se agrega (D4). Decide: equipo; actualizar KB 04.
3. **Idempotencia de cancelar** (RN-EX-01 "ante reintentos del mismo token"): *por defecto* solo `confirmar` es idempotente en el dominio, y C-15 resuelve los reintentos de cancelar en su capa. Decide: responsable de C-15.
4. **Asistencia en el instante exacto de inicio**: "después de la hora de inicio" (RN-TU-01). *Por defecto*: el instante de inicio se acepta. Cambiarlo es un escenario. Decide: product owner.
5. **Lectura de `prestacion` y `sillon` desde `turnos`**: KB 08 pide pasar por servicios. *Por defecto*: repositorios de solo lectura de `consultorio/`, hasta que C-08 exponga un servicio de lectura. Decide: revisor de C-08.
6. **`TurnoLiberado` para sobreturnos**: RN-TU-06 dice "todo turno", pero liberar un sobreturno no libera el horario si el turno común sigue. *Por defecto*: se publica con `esSobreturno` y C-17 decide. Decide: responsable de C-17.
7. **Reprogramación**: el turno nuevo copia el `origen` del original, nunca es sobreturno y toma la duración **actual** de la prestación (RN-AG-03: es una reserva nueva). El horario propio del original no cuenta como ocupado (escenario de la spec). `cancelado_por` no se registra al reprogramar, así que C-21 no sabe quién reprogramó; la auditoría sí lo guarda con el actor. Decide: product owner (C-12 y C-21).
8. **Emitir un segundo token para el mismo turno** (por ejemplo, para reenviar el link): *por defecto* se rechaza mientras haya uno vigente; reenviar implica revocar y emitir. Decide: responsables de C-12 y C-15.
9. **`@Version` en `Paciente`**: KB 04 solo lo pide para `turno`; la ficha dice "entidades". *Por defecto*: también en `paciente` (D2). Decide: equipo.
10. **Normalización de DNI**: solo se quitan puntos, espacios y guiones; cualquier otro carácter se rechaza (D9). Decide: product owner, junto con PA-06.
11. **Inconsistencia en KB 07 §Flujo 4**: dice que un sobreturno cargado antes de la aceptación hace que la exclusión rechace el insert, pero los sobreturnos están fuera de la restricción (RN-AG-01). No afecta a C-10. Decide: responsable de C-17.
12. **Texto del paciente en `TurnoAfectado`**: C-08 fijó un `String paciente` sin formato. *Por defecto*: `Nombre Apellido` (D11). Decide: responsable de C-09, que lo muestra.
