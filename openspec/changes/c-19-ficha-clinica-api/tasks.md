# Tasks

> **Governance CRITICO (datos de salud)**: el apply requiere aprobación humana explícita antes de escribir código, y revisión de CODEOWNERS en el PR. No empezar por el grupo 1 sin esa aprobación.
>
> Los tests de integración usan PostgreSQL real con Testcontainers (`AbstractIntegrationTest`, `AbstractTenantIsolationTest`). Nunca H2 ni mocks de la base: la inmutabilidad solo existe en PostgreSQL. Datos siempre ficticios: pacientes `Paciente Ficticio`, DNI `11111111`–`99999999`, emails `@example.com`, texto clínico `TEXTO-CLINICO-FICTICIO`, nota `NOTA-FICTICIA`. Ningún texto clínico, nota ni DNI en los logs, en las URLs ni en `auditoria`.

## 0. Decisiones previas

- [x] 0.1 Revisar con el equipo las Open Questions 1 a 9 de `design.md` y registrar en ese archivo la decisión de cada una (o confirmar el valor por defecto). **PA-05** (preguntas 1 y 2) la decide el odontólogo de referencia y **PA-07** (pregunta 3) el product owner con asesoría legal; ninguna de las dos se cierra en este change. Si cambia la 1 (catálogo o criterio de vigencia), la 5 (número de migración) o la 6 (largo del texto), actualizar specs y tareas con `openspec-update-change` **antes** de seguir. Verificar que ninguna queda sin decisión ni valor por defecto confirmado
- [x] 0.2 Confirmar con la responsable de C-19 (m4) la aprobación explícita del governance CRITICO para pasar a escribir código, y dejarla asentada en el PR. Verificar que la autorización está registrada antes de la tarea 1.1

## 1. Esquema append-only (design D1, D2 y D3)

- [x] 1.1 Crear `V9__clinica.sql` con `odontograma_registro` y `evolucion_clinica` (columnas de KB 04, `CHECK` de cara, estado, situación y pieza FDI real, `CHECK` de largo de `texto`, `UNIQUE (reemplaza_id)` y `UNIQUE (rectifica_id)`, índices de D1), la función `clinica_inmutable()` y los dos *triggers* `BEFORE UPDATE OR DELETE`, más la revocación condicional de `UPDATE`/`DELETE` para un rol no dueño. Verificar que `git diff --stat main -- backend/src/main/resources/db/migration/` solo muestra el archivo nuevo y que `V1` a `V8` quedan intactas
- [x] 1.2 Escribir `ClinicaSchemaIntegrationTest extends AbstractIntegrationTest` (JDBC): `V9` aplicada en `flyway_schema_history`; piezas `11`, `48`, `51` y `85` aceptadas y `19`, `20`, `56`, `99` rechazadas; cara, estado y situación fuera del catálogo rechazados; `texto` en blanco y de 5001 caracteres rechazados; segunda fila con el mismo `reemplaza_id` rechazada, ídem `rectifica_id`. Verificar que pasa junto con los tests de esquema de C-01, C-04, C-06, C-08 y C-10 sin cambios
- [x] 1.3 Escribir `ClinicaInmutabilidadIntegrationTest extends AbstractIntegrationTest` (JDBC, **el test central del change**): `UPDATE` y `DELETE` sobre `odontograma_registro` y sobre `evolucion_clinica` abortados por la base, con la fila intacta y legible después de cada intento. Verificar que los cuatro casos fallan en la base, no en el ORM

## 2. Dominio de la ficha (design D3 y D6; specs `dental-chart` y `clinical-notes`)

- [x] 2.1 Crear `PiezaFdi` (validación y clasificación en permanente o temporaria), `CaraDental`, `EstadoPieza` (catálogo **provisorio**, PA-05, con un comentario que lo diga), `SituacionPieza` y `PiezaFdiInvalidaException` en `ar.turnos.clinica`. Verificar con `PiezaFdiTest` (unitario, sin Spring): los 32 códigos permanentes y los 20 temporarios aceptados, y `0`, `10`, `19`, `20`, `29`, `30`, `39`, `40`, `49`, `50`, `56`, `86`, `99` rechazados
- [x] 2.2 Crear `OdontogramaRegistro` y `EvolucionClinica` sobre `BaseTenantEntity`, inmutables (campos solo por constructor, sin *setters*, `@Immutable`) y con relaciones como `UUID`. Verificar que el contexto arranca con `ddl-auto: validate` contra `V9` y que `grep -rn "void set" backend/src/main/java/ar/turnos/clinica` no devuelve ningún *setter* en las dos entidades

## 3. Odontograma: servicio, vigente e historial (design D4, D5, D8 y D9; spec `dental-chart`)

- [x] 3.1 Crear `OdontogramaRepository` con la consulta de estado vigente (último registro por `paciente_id`, `pieza`, `cara`, desempatado por `id`, filtrado por tenant) y la de historial por pieza ordenado por fecha. Verificar que el contexto arranca y que ninguna consulta usa SQL nativo sin `consultorio_id`, o que lo incluye explícitamente
- [x] 3.2 Crear `OdontogramaService.registrar(...)` (resuelve el paciente con `PacienteService.obtener`, valida la pieza, valida `reemplazaId` contra el mismo paciente, pieza y cara, traduce la `UNIQUE` de `reemplaza_id` a conflicto con `shared.persistence.Restricciones`, toma autor del contexto de sesión e instante del `Clock`, audita `ODONTOGRAMA_REGISTRO` con pieza y cara) y los métodos de lectura `vigente(pacienteId)` e `historial(pacienteId, pieza)`, **ambos `@Transactional` sin `readOnly`** y auditando `FICHA_LEIDA` con la sección (design D9). Verificar con `OdontogramaServiceIntegrationTest` los escenarios de la spec `dental-chart`: registro completo, autor y fecha puestos por el servidor, último registro de la misma cara, caras independientes, pieza sin registros, paciente sin odontograma, historial con una corrección, corrección válida, referencia a otra pieza, registro ya corregido, referencia inexistente, alta rechazada sin auditoría y `FICHA_LEIDA` por lectura
- [x] 3.3 Escribir `OdontogramaAislamientoIntegrationTest extends AbstractTenantIsolationTest`: listado propio, registro ajeno por id, corrección que referencia un registro de B, alta en A, alta con consultorio ajeno y consulta sin contexto. Verificar que pasa

## 4. Evoluciones: servicio y rectificación (design D5, D8 y D9; spec `clinical-notes`)

- [x] 4.1 Crear `EvolucionRepository` (listado cronológico por paciente filtrado por tenant, con la marca de rectificada derivada de la existencia de otra fila que la referencia) y la consulta de solo lectura que valida que un `turnoId` exista y sea del paciente (design D8). Verificar que el contexto arranca con `ddl-auto: validate`
- [x] 4.2 Crear `EvolucionService.registrar(...)` (texto obligatorio con el límite de D1, `turnoId` opcional validado contra el paciente, `rectificaId` opcional validado contra el mismo paciente con traducción de la `UNIQUE` a conflicto, autor e instante del servidor, auditoría `EVOLUCION_REGISTRO` **sin el texto**) y `listar(pacienteId)` `@Transactional` sin `readOnly` con auditoría `FICHA_LEIDA`. Verificar con `EvolucionServiceIntegrationTest` los escenarios de la spec `clinical-notes`: alta, texto en blanco, texto de 5001 caracteres, autor y fecha del servidor, turno propio, sin turno, turno de otro paciente, turno inexistente, rectificación válida, evolución de otro paciente, evolución ya rectificada, referencia inexistente, listado con una rectificación, paciente sin evoluciones, alta rechazada sin auditoría y `datos` de auditoría sin el texto
- [x] 4.3 Escribir `EvolucionAislamientoIntegrationTest extends AbstractTenantIsolationTest`: listado propio, evolución ajena por id, rectificación que referencia una evolución de B, alta en A, alta con consultorio ajeno y consulta sin contexto. Verificar que pasa

## 5. API y autorización (design D7 y D9; specs `clinical-record-access`, `dental-chart`, `clinical-notes`)

- [x] 5.1 Crear los DTO de request y response (*records* con Bean Validation, **sin `consultorioId`** en ningún request, sin exponer entidades JPA) y el controller de la ficha con las cuatro operaciones de D7 y `@PreAuthorize("hasRole('ODONTOLOGO')")` a nivel de clase. Verificar que `grep -rn "consultorioId" backend/src/main/java/ar/turnos/clinica` no muestra ningún campo de request y que las rutas declaradas son solo sub-recursos de `/api/pacientes/{pacienteId}`
- [x] 5.2 Crear `ClinicaExceptionHandler` (`@RestControllerAdvice`, `@Order(HIGHEST_PRECEDENCE)`): paciente inexistente o ajeno → 404, pieza o referencia inválida y datos incoherentes → 400, registro o evolución ya corregidos → 409, todo como `ProblemDetail` y sin texto clínico en el `detail`. Verificar con `FichaClinicaApiIntegrationTest` que cada caso devuelve el status y el formato de la spec `api-errors`
- [x] 5.3 Completar `FichaClinicaApiIntegrationTest` con los escenarios de `clinical-record-access` por la API real (`MockMvc` con sesión): `ODONTOLOGO` de A con paciente de A → 200/201; `RECEPCION` → 403 en las cuatro operaciones; sin sesión → 401; `ADMIN_SAAS` → rechazado; paciente de B → 404 con el mismo cuerpo que un id inexistente; escritura sobre paciente de B → 404 sin registros nuevos; `PUT`, `PATCH` y `DELETE` sobre las rutas de la ficha → 405. Verificar que pasa
- [x] 5.4 Escribir `FichaLeidaAuditoriaIntegrationTest`: lectura del odontograma y de las evoluciones dejan una `FICHA_LEIDA` cada una con consultorio, usuario, id del paciente y sección; dos lecturas seguidas dejan dos filas; rechazo por rol y rechazo por paciente ajeno **no** dejan ninguna fila. Verificar que pasa

## 6. Privacidad de los datos clínicos (design D10; spec `clinical-record-access`)

- [x] 6.1 Escribir `ClinicaSinDatosSensiblesIntegrationTest` con `OutputCaptureExtension`: las cuatro operaciones con `TEXTO-CLINICO-FICTICIO`, `NOTA-FICTICIA` y un DNI ficticio; ni el log de la aplicación ni ninguna fila de `auditoria` contienen esos valores, y las rutas usadas no llevan DNI ni datos clínicos. Verificar que pasa
- [x] 6.2 Revisar que ninguna firma de log ni mensaje de excepción de `ar.turnos.clinica` reciba `texto` ni `nota`. Verificar con `grep -rn "texto\|nota" backend/src/main/java/ar/turnos/clinica` que no aparecen en llamadas a `log.` ni en los mensajes de las excepciones

## 7. Integración y entrega

- [x] 7.1 Correr `./gradlew build` en `backend/` con todos los tests (C-01 a C-10 más C-19) en verde y sin tests omitidos por Docker. Verificar en el run del PR
- [x] 7.2 Escribir `knowledge-base/entrega/C-19.md`: qué se hizo, cómo se verificó, cómo consumir la API de la ficha desde C-20 (contrato de las cuatro operaciones, formato del estado vigente y del historial, códigos de error), por qué el estado vigente se calcula y no se guarda, el mecanismo de inmutabilidad y qué implica para cualquier corrección futura, las decisiones de las Open Questions, el estado de **PA-05** (catálogo provisorio, a cerrar antes de cargar datos reales) y de **PA-07** (sin resolver, qué quedaría sujeto a confirmación), el riesgo de orden `V8`/`V9` en bases de desarrollo, y las correcciones a la KB 04 (validación FDI real, `UNIQUE` de las referencias, límite de `texto`). Verificar que el archivo existe y cubre esos puntos
- [x] 7.3 Anotar en `knowledge-base/10_preguntas_abiertas.md` que C-19 implementó el catálogo de estados de forma provisoria y que PA-05 sigue abierta con impacto ya en producción de código, y que PA-07 no fue tocada por C-19. Verificar que las dos filas quedan actualizadas sin cerrar ninguna de las dos preguntas

## Workflow follow-up

- Abrir el PR solo con autorización de la responsable (m4) y pedir revisión a CODEOWNERS y al responsable de C-20, que consume esta API (governance CRITICO).
- Al fusionar, marcar `[x]` C-19 en `CHANGES.md` y archivar el change con `openspec-archive-change`.
