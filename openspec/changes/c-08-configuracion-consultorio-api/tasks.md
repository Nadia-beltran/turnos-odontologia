# Tasks

> Strict TDD: en cada tarea, primero el test que falla (RED), luego el mínimo código (GREEN), triangular y refactorizar. Tests de persistencia y HTTP siempre con PostgreSQL real (Testcontainers). Correr la suite existente como red de seguridad antes de tocar archivos existentes.

## 1. Esquema V6

- [x] 1.1 RED: test de esquema (`ConfiguracionSchemaIntegrationTest`) que verifica las tres tablas, las columnas de reglas con defaults 60/60/48 y que la base rechaza `duracion_min` 32 y 485, `dia_semana` 8, `hora_fin <= hora_inicio`, `fin <= inicio`, tipo de bloqueo desconocido, `horas_recordatorio` 24 y `horizonte_reserva_dias` 0, y un nombre de prestación repetido en el mismo consultorio (y lo acepta en otro). GREEN: `V6__configuracion.sql` (design D1). Verificar con el test y con `SchemaMigrationsIntegrationTest` y `FlywayChecksumIntegrationTest` en verde.
- [x] 1.2 RED: test de backfill: un consultorio insertado antes de V6 (Flyway `target` 5.1 + migrate) termina con las 5 prestaciones y 5 franjas. GREEN: `INSERT ... SELECT` en V6. Verificar con el test.

## 2. Entidades y aislamiento

- [x] 2.1 RED: tests de aislamiento para `Prestacion`, `HorarioAtencion` y `Bloqueo` siguiendo `SillonAislamientoIntegrationTest` (listado propio, ajeno por id es null, alta asigna consultorio, alta ajena falla). GREEN: entidades sobre `BaseTenantEntity`, `TipoBloqueo` y repositorios; `Consultorio` suma las tres reglas. Verificar con los tests.

## 3. Seed del alta (account-registration)

- [x] 3.1 RED: extender `RegistroIntegrationTest` "Registro exitoso" para exigir 5 prestaciones sugeridas y 5 franjas lunes a viernes 09:00–18:00, y "Falla a mitad del alta" para exigir que no queden prestaciones ni franjas. GREEN: `ConfiguracionInicialListener` con `@EventListener(ConsultorioRegistrado)` (design D7). Verificar con los tests y la suite de auth en verde.

## 4. Datos, slug y reglas del consultorio (clinic-profile)

- [x] 4.1 Hacer `AbstractAuthIntegrationTest` pública para reutilizarla desde `ar.turnos.consultorio` (design D10); verificar que la suite de auth sigue en verde.
- [x] 4.2 RED: `ConsultorioApiIntegrationTest` con los escenarios de "Consulta de los datos del consultorio" (odontólogo, recepción, sin sesión → 401). GREEN: `ConsultorioController` `GET /api/consultorio` + DTO de respuesta. Verificar con el test.
- [x] 4.3 RED: escenarios de "Edición de los datos y reglas" (edición válida con auditoría y estado previo, recepción → 403, sin nombre → 400). GREEN: `PUT /api/consultorio`, `ConsultorioService`, `@PreAuthorize`, `AuditService` (`CONSULTORIO_ACTUALIZADO`). Verificar con el test.
- [x] 4.4 RED: escenarios de "Slug válido y único" (formato inválido → 400, slug ajeno → 409, slug propio → 200) y de "Reglas acotadas" (24 → 400, 25 → 200, horizonte 0 → 400). GREEN: Bean Validation del DTO, `ConflictoException` + advice de configuración (409, también al traducir `DataIntegrityViolationException`). Verificar con el test.

## 5. Horario semanal (opening-hours)

- [x] 5.1 RED: test unitario de la validación de franjas: superpuestas rechazadas, contiguas aceptadas, fin ≤ inicio rechazado, dos franjas en días distintos con mismo horario aceptadas. GREEN: validador puro en `HorarioService` (design D3). Verificar con el test.
- [x] 5.2 RED: `HorarioApiIntegrationTest`: `GET` del horario por defecto; `PUT` con dos franjas el lunes (200 y auditoría `HORARIOS_REEMPLAZADOS` con el horario previo); recepción → 403; superpuestas → 400 sin cambios; día 8 → 400; reemplazo vacío en A no toca B. GREEN: `HorarioController`, reemplazo atómico con lock pesimista sobre el consultorio, `ConfiguracionInvalidaException` → 400. Verificar con el test.

## 6. Prestaciones (treatment-catalog)

- [x] 6.1 RED: `PrestacionApiIntegrationTest` con listado de sugeridas, alta válida (201 + auditoría), recepción → 403, reactivación por `PUT`. GREEN: `PrestacionController` y `PrestacionService` (`PRESTACION_CREADA`, `PRESTACION_ACTUALIZADA`). Verificar con el test.
- [x] 6.2 RED: validaciones: 32 min → 400, 5 y 480 → 201, 485 → 400, nombre repetido → 409, mismo nombre en otro consultorio → 201. GREEN: Bean Validation (`@Min(5) @Max(480)` + múltiplo de 5) y 409 por nombre. Verificar con el test.
- [x] 6.3 RED: `DELETE` desactiva (204, sigue listada con `activa` falso, auditoría `PRESTACION_DESACTIVADA`) y `PUT`/`DELETE` de una prestación ajena → 404 sin cambios. GREEN: baja lógica (design D4). Verificar con el test.

## 7. Bloqueos (schedule-blocks)

- [x] 7.1 RED: `BloqueoApiIntegrationTest`: alta de feriado 2026-12-25T00:00–2026-12-26T00:00 → 201, en la base `2026-12-25T03:00Z`, `creado_por` = usuario de la sesión, `turnosAfectados` vacía y auditoría `BLOQUEO_CREADO`; fin = inicio → 400; tipo `LICENCIA` → 400. GREEN: `BloqueoController`, `BloqueoService`, conversión con la zona del consultorio (design D5), puerto `TurnosAfectadosPorBloqueo` + `SinTurnosAfectados` (design D6). Verificar con el test.
- [x] 7.2 RED: `GET` ordenado por inicio con offset `-03:00` (como recepción) y sin bloqueos ajenos; `DELETE` propio por recepción → 204 + auditoría `BLOQUEO_ELIMINADO`; `DELETE` ajeno → 404 y sigue existiendo. GREEN: listado y borrado. Verificar con el test.

## 8. Cierre

- [x] 8.1 Correr `./gradlew test` completo en `backend/` y verificar todo en verde, incluidos los tests de auth, tenancy y Flyway.
- [x] 8.2 Dejar el handoff en `knowledge-base/entrega/C-08.md` (qué se hizo, cómo se verificó, y para C-10: implementar `TurnosAfectadosPorBloqueo` y borrar `SinTurnosAfectados`; convención de hora local en requests) y verificar que el archivo existe.

## Workflow follow-up

- PR a `main` con autorización de la persona; al fusionar, marcar `[x]` C-08 en `CHANGES.md`.
- Archivar el change con `/opsx:archive` tras la revisión.
