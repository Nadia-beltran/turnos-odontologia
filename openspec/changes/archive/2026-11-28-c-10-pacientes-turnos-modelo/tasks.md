# Tasks

> Los tests de integración usan PostgreSQL real con Testcontainers (`AbstractIntegrationTest`, `AbstractTenantIsolationTest`). Nunca H2 ni mocks de la base. Datos siempre ficticios: DNI `11111111` a `99999999`, teléfonos `+54 11 0000-00NN`, emails `@example.com`. Ningún DNI, email, teléfono ni token en los logs.

## 0. Decisiones previas

- [ ] 0.1 Revisar con el equipo las Open Questions 2 a 12 de `design.md` (la 1 ya está resuelta) y registrar en ese archivo la decisión de cada una (o confirmar el valor por defecto). Si cambia la 2 (`consultorio_id` en `token_gestion`) o la 7 (reprogramación), actualizar specs y tareas con `openspec-update-change` antes de seguir. Verificar que ninguna queda sin decisión ni valor por defecto confirmado

## 1. Esquema (design D1)

- [x] 1.1 Crear `V7__pacientes_turnos.sql` con `paciente`, `turno` (incluida `turno_sin_solapamiento` copiada de KB 04, `CHECK (fin > inicio)` y el CHECK de cancelación) y `token_gestion` (con `consultorio_id` y el índice único parcial de vigencia). Verificar que `git diff --stat main -- backend/src/main/resources/db/migration/V[1-6]*` está vacío
- [x] 1.2 Escribir `PacientesTurnosSchemaIntegrationTest extends AbstractIntegrationTest` (JDBC): `V7` aplicada en `flyway_schema_history`; DNI `11.111.111` rechazado por la base; UNIQUE (`consultorio_id`, `dni`); turno con `fin = inicio` rechazado; dos turnos activos superpuestos insertados por SQL rechazados con SQLState `23P01`; sobreturno superpuesto aceptado; segundo token sin revocar del mismo turno rechazado. Verificar que pasa junto con los tests de esquema de C-01, C-04, C-06 y C-08 sin cambios

## 2. Pacientes (design D2 y D9; spec `patient-registry`)

- [x] 2.1 Crear `Dni.normalizar` y `DniInvalidoException`. Verificar con `DniTest` (unitario): `11.111.111` → `11111111`, `1000000` y `100000000` válidos, `123456` y `1000000000` inválidos, `AB111111` inválido, espacios y guiones quitados
- [x] 2.2 Crear `Paciente` (`@Version`, DNI sin *setter*) y `PacienteRepository`. Verificar que el contexto arranca con `ddl-auto: validate`
- [x] 2.3 Crear `PacienteService` (`alta`, `actualizarContacto`, `buscarPorDni`) con auditoría `PACIENTE_CREADO` y `PACIENTE_ACTUALIZADO` y traducción de la UNIQUE a `DniDuplicadoException`. Verificar con `PacienteServiceIntegrationTest`: alta completa, sin teléfono, DNI duplicado sin cambios ni auditoría, mismo DNI en otro consultorio, modificación con valores previos en `datos`, DNI inmutable, modificaciones concurrentes con conflicto de versión, y con `OutputCaptureExtension` que el log no contiene el DNI, el email ni el teléfono ficticios
- [x] 2.4 Escribir `PacienteAislamientoIntegrationTest extends AbstractTenantIsolationTest`: listado propio, id ajeno, DNI ajeno, alta en A, alta con consultorio ajeno, modificación ajena y consulta sin contexto. Verificar que pasa

## 3. Turnos: dominio y esquema JPA (design D2 y D3)

- [x] 3.1 Crear `TurnoEstado` (con `puedePasarA`), `OrigenTurno`, `CanceladoPor`, `TransicionInvalidaException` y `Turno` (`@Version`, relaciones como ids, métodos de transición sin *setter* de estado). Verificar con `TurnoEstadoTest` (unitario, tabla completa estado × destino de RN-TU-01), `CANCELADO` y `REPROGRAMADO` sin salida, `confirmar()` idempotente sobre `CONFIRMADO`, asistencia rechazada 1 minuto antes del inicio y aceptada en el instante de inicio, y corrección `ATENDIDO` ↔ `AUSENTE`
- [x] 3.2 Crear `TurnoRepository` con `activosEntre(desde, hasta)` (design D10). Verificar que el contexto arranca con `ddl-auto: validate`

## 4. Turnos: servicio, exclusión y evento (design D6, D7 y D8; spec `appointment-lifecycle`)

- [x] 4.1 Crear `TurnoService.crear` (sillón del consultorio, `fin` desde la duración actual, `flush()`, traducción de `turno_sin_solapamiento` a `HorarioOcupadoException`, auditoría `TURNO_CREADO`) y `turnosActivosEntre`. Verificar con `TurnoExclusionIntegrationTest`: turno manual de 13:00Z a 13:30Z, paciente y prestación ajenos, superpuesto, contiguo, cancelado que libera, `AUSENTE` que ocupa, sobreturno sobre activo, común sobre sobreturno, mismo horario en dos consultorios, prestación modificada después sin cambiar el turno, y alta rechazada sin auditoría
- [x] 4.2 Escribir `TurnoConcurrenciaIntegrationTest`: dos hilos con `CountDownLatch` crean el mismo horario, cada uno con su transacción y su `TenantContext`; exactamente uno se confirma y el otro recibe `HorarioOcupadoException`, repetido 20 veces. Verificar que pasa sin intermitencias en tres corridas seguidas
- [x] 4.3 Crear `TurnoLiberado` y `TurnoService.confirmar`, `cancelar`, `registrarAsistencia` y `corregirAsistencia` con su auditoría y el `Clock` inyectado. Verificar con `TurnoTransicionesIntegrationTest`: confirmación, confirmación repetida sin auditoría nueva, cancelación con `cancelado_por` y fecha, transiciones inválidas sin cambios ni auditoría, asistencia antes y después del inicio con reloj fijo, corrección con estado previo, turno cancelado que sigue existiendo, y dos transiciones concurrentes con conflicto de versión
- [x] 4.4 Escribir `TurnoLiberadoIntegrationTest` con un `@TransactionalEventListener(AFTER_COMMIT)` solo de test: cancelación confirmada avisa con todos los campos y motivo `CANCELADO`; cancelación revertida no avisa y el turno sigue `RESERVADO`; confirmación no avisa; sobreturno cancelado avisa con `esSobreturno = true`. Verificar que pasa
- [x] 4.5 Escribir `TurnoAislamientoIntegrationTest extends AbstractTenantIsolationTest`: listado propio, id ajeno, cancelación ajena sin cambios, alta con consultorio ajeno, modificación ajena y consulta sin contexto. Verificar que pasa
- [x] 4.6 Crear `TurnosAfectadosPorBloqueoJpa` (consulta JPQL en `TurnoRepository` con proyección a `TurnoAfectado`, design D11) y borrar `consultorio/SinTurnosAfectados.java` en el mismo commit. Verificar con `TurnosAfectadosPorBloqueoIntegrationTest` (sobre `AbstractConfiguracionApiTest` de C-08, por `POST /api/bloqueos`): feriado sobre un turno `CONFIRMADO` lo lista con id, inicio, `Paciente Ficticio` y `Consulta`, y el turno sigue `CONFIRMADO`; cancelado y contiguos fuera; superposición parcial y sobreturno ordenados por inicio; turno de otro consultorio fuera; la respuesta no contiene el DNI, el email ni el teléfono ficticios. Verificar además que `BloqueoApiIntegrationTest` de C-08 sigue pasando sin cambios y que `grep -rn "SinTurnosAfectados" backend/src` no devuelve nada

## 5. Tokens de gestión (design D4 y D5; spec `appointment-tokens`)

- [x] 5.1 Crear `TokenGestion`, `TokenGestionRepository` y `TokenService` (`emitir`, `revocar`, `resolver`), con el único `comoSistema(` de C-10 en `resolver`. Verificar con `grep -rn "comoSistema(" backend/src/main/java/ar/turnos/turnos backend/src/main/java/ar/turnos/pacientes` que hay una sola ocurrencia
- [x] 5.2 Escribir `TokenServiceIntegrationTest`: solo se guarda el hash de 64 hex y ninguna columna contiene el token; vencimiento igual al inicio; tokens distintos por turno; segundo token rechazado con uno vigente y aceptado tras revocar; resolución vigente sin contexto devuelve turno y consultorio; revocado, vencido en el instante de inicio (reloj fijo) e inexistente con su motivo; revocar sin token vigente sin cambios. Verificar que pasa
- [x] 5.3 Escribir `TokenGestionAislamientoIntegrationTest extends AbstractTenantIsolationTest`: listado propio, revocación ajena falla como turno inexistente y el token de B sigue vigente, consulta sin contexto. Verificar que pasa

## 6. Reprogramación (design D6; specs `appointment-lifecycle` y `appointment-tokens`)

- [x] 6.1 Crear `TurnoService.reprogramar` (original `REPROGRAMADO` con `flush()` antes del insert, turno nuevo con `turno_origen_id`, rotación de token, auditoría `TURNO_REPROGRAMADO` con el id nuevo y publicación de `TurnoLiberado`). Verificar con `ReprogramacionIntegrationTest`: reprogramación exitosa; horario nuevo ocupado deja el original `CONFIRMADO`, sin turno nuevo, con su token vigente y sin aviso; corrimiento de 10:15Z dentro del propio horario aceptado; reprogramar un `REPROGRAMADO` rechazado; token original revocado y token nuevo que resuelve el turno nuevo; aviso con el horario original y motivo `REPROGRAMADO`
- [x] 6.2 Escribir `SinDatosSensiblesEnLogsIntegrationTest` con `OutputCaptureExtension`: alta de paciente, alta de turno, emisión de token y reprogramación; ni el log ni las filas de `auditoria` contienen los tokens en claro, y el log no contiene DNI, email ni teléfono ficticios. Verificar que pasa

## 7. Integración y entrega

- [ ] 7.1 Correr `./gradlew build` en `backend/` con todos los tests (C-01 a C-10) en verde y sin tests omitidos por Docker. Verificar en el run del PR
- [x] 7.2 Escribir `knowledge-base/entrega/C-10.md`: qué se hizo, cómo se verificó, cómo usar `PacienteService`, `TurnoService`, `TokenService` y `TurnoLiberado` desde C-11, C-12, C-14, C-15, C-17 y C-19, decisiones de las Open Questions, el puerto `TurnosAfectadosPorBloqueo` ya implementado (formato del paciente para C-09), y correcciones a la KB 04 (`consultorio_id` en `token_gestion`, `version` en `paciente`, CHECKs nuevos). Verificar que el archivo existe y cubre esos puntos

## Workflow follow-up

- Abrir el PR solo con autorización de la responsable (m2) y pedir revisión a los responsables de C-11 y C-19 y a CODEOWNERS (governance CRITICO).
- Al fusionar, marcar `[x]` C-10 en `CHANGES.md` y archivar el change.

## Notas de archivo (2026-11-28)

Archivado con 2 tareas pendientes, no marcadas como hechas:

- **0.1** Decisiones del equipo sobre las Open Questions 2 a 12 de `design.md`: sin registrar. Siguen vigentes los valores por defecto de `design.md`.
- **7.1** `./gradlew build` con C-01 a C-10 en verde: falta verificarlo en el CI del PR. La casilla estaba marcada `[x]` y se desmarcó al archivar.
