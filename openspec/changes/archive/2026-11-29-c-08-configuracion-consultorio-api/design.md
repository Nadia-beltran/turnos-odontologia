# Design

## Context

- Ver proposal.md (Why). Requisitos en `specs/clinic-profile`, `specs/opening-hours`, `specs/treatment-catalog`, `specs/schedule-blocks` y el delta de `specs/account-registration`.
- Ya existe: `Consultorio` (raíz del tenant, sin filtro), `Sillon` sobre `BaseTenantEntity` (filtro `tenant` + validación de escritura), `TenantContext`, `AuditService.registrar(accion, entidad, id, datos)`, `ApiExceptionHandler` (400 con `errors` por campo), `@EnableMethodSecurity` con `@PreAuthorize("hasRole('ODONTOLOGO')")`, `UsuarioSesion` como principal, y el evento `ConsultorioRegistrado` publicado dentro de la transacción y del contexto del consultorio en `RegistroService.alta`.
- Migraciones presentes: V1, V2, V3, V4, V5, V5_1. `V6__configuracion.sql` va después de 5.1 sin colisión.
- La tabla `turno` no existe hasta C-10 (V7).

## Goals / Non-Goals

**Goals:**
- Esquema y API de configuración listos para que C-10 y C-11 los consuman sin cambios de contrato.
- Aislamiento por consultorio garantizado por `BaseTenantEntity`, no por cada consulta.

**Non-Goals:**
- Cambiar `zona_horaria` (se lee, no se edita: cambiarla reinterpreta horarios y bloqueos).
- Modo solo lectura de consultorios `SUSPENDIDO` (RN-MT-03): no hay enforcement global aún; queda para C-23 o un change transversal.
- Filtros por rango en `GET /api/bloqueos` y paginación.
- Unicidad de nombre de prestación sin distinguir mayúsculas.

## Decisions

### D1. Migración V6 con CHECKs y backfill
- `ALTER TABLE consultorio ADD COLUMN` de las tres reglas con sus DEFAULT (60, 60, 48) y CHECK de rango (0..10080, 1..365, 25..168).
- `prestacion`, `horario_atencion`, `bloqueo` según 04, con `consultorio_id NOT NULL` + índice, CHECKs de 04 (`duracion_min`, `dia_semana`, `hora_fin > hora_inicio`, `fin > inicio`, `tipo`), `UNIQUE (consultorio_id, nombre)` en prestación, `bloqueo.creado_por uuid REFERENCES usuario`, índice `(consultorio_id, inicio)` en bloqueo y `created_at/updated_at`.
- Backfill: `INSERT ... SELECT` de las prestaciones sugeridas y el horario por defecto para cada consultorio existente (`gen_random_uuid()`, core desde PG 13). Así ningún consultorio queda sin configuración.
- Sin restricción de exclusión para franjas: 04 dice "validado en el servicio" y el reemplazo es atómico (D3).
- Alternativa descartada: topes superiores sin CHECK. Se ponen en la base para que un bug de servicio no guarde un recordatorio de 1 h. Los topes (7 días, 365 días, 168 h) son una suposición razonable, no vienen de la KB.

### D2. Entidades y paquete
Todo en `ar.turnos.consultorio`: `Prestacion`, `HorarioAtencion`, `Bloqueo` (+ `TipoBloqueo`) extienden `BaseTenantEntity`; repositorios Spring Data; un servicio por recurso (`ConsultorioService`, `HorarioService`, `PrestacionService`, `BloqueoService`) y un controller por recurso, con DTOs `record` + Bean Validation. `Consultorio` suma los tres campos y métodos `actualizarDatos(...)`/`actualizarReglas(...)`. El consultorio se carga con `consultorios.findById(TenantContext.requerido())`: es la raíz, no tiene filtro.

### D3. Horarios: reemplazo total con lock
`PUT` recibe la semana completa. El servicio valida (día, fin > inicio, sin solapes por día con intervalos semiabiertos `[inicio, fin)`: ordenar por inicio y comparar vecinos), toma `PESSIMISTIC_WRITE` sobre la fila del consultorio para serializar dos `PUT` concurrentes, borra las franjas del consultorio, hace `flush` e inserta las nuevas. Las horas son `LocalTime` en la hora local del consultorio (horario de pared semanal; RN-EX-02 aplica a instantes, no a horarios recurrentes).
- Alternativa descartada: CRUD por franja. Obliga al cliente a orquestar varios llamados y deja estados intermedios superpuestos.

### D4. Prestaciones: baja lógica
`DELETE` pone `activa = false`; `PUT` puede reactivarla. Motivo: `turno` (C-10) tendrá FK a `prestacion` y US-012 exige que desactivar no afecte turnos. `GET` lista activas e inactivas con el flag; el filtro "solo reservables y activas" es del endpoint público (C-11).

### D5. Bloqueos: hora local en la entrada, offset en la salida
Request: `inicio`/`fin` como `LocalDateTime` sin offset, interpretados en `consultorio.zona_horaria` y convertidos a `Instant` (UTC). Response: `OffsetDateTime` en esa zona. El frontend sin librerías no tiene que convertir zonas. Esta convención la deberían repetir C-10 y C-12 (dejarlo en engram). `creado_por` sale de `UsuarioSesion.usuarioId()`, nunca del body. `DELETE` es borrado físico (no es tabla append-only) con auditoría del estado previo.

### D6. Turnos afectados: puerto que C-10 completa
Interfaz `TurnosAfectadosPorBloqueo` en `ar.turnos.consultorio` con `List<TurnoAfectado> buscar(Instant inicio, Instant fin)` (`TurnoAfectado`: id, inicio, paciente, prestación; campos sin datos clínicos). En C-08 la única implementación es `SinTurnosAfectados` (devuelve `List.of()`), marcada `// shortcut: lista vacía hasta que exista turno; C-10 la reemplaza`. C-10 crea la implementación real en `ar.turnos.turnos` (dependencia turnos → consultorio, la dirección correcta) y **borra** `SinTurnosAfectados`. `POST /api/bloqueos` responde `{ bloqueo, turnosAfectados }`.
- Alternativa descartada: `@ConditionalOnMissingBean` para el default; en configuración de usuario el orden de evaluación no está garantizado.

### D7. Seed del alta por listener
`ConfiguracionInicialListener` con `@EventListener(ConsultorioRegistrado.class)` (síncrono, misma transacción y mismo `TenantContext` que publica `RegistroService`) crea las cinco prestaciones y las cinco franjas. Si falla, se revierte el alta completa (RN-AU-01). La lista de sugeridas vive como constante en el listener: el backfill de V6 la repite en SQL a propósito (una migración no puede depender del código).

### D8. Errores y permisos
- Validación de campos: Bean Validation → 400 vía `ApiExceptionHandler`. Slug: `@Size(min=3,max=60)` + `@Pattern("^[a-z0-9]+(-[a-z0-9]+)*$")`; se rechaza en vez de normalizar (contrato explícito; `Slugs` de auth queda como está).
- Reglas de negocio (franjas superpuestas, fin ≤ inicio en bloqueo): `ConfiguracionInvalidaException` → 400 Problem Details; conflictos (slug tomado, nombre de prestación repetido) → `ConflictoException` → 409. Se chequea antes de guardar y también se traduce `DataIntegrityViolationException` de esas UNIQUE a 409 para la carrera. Un `@RestControllerAdvice` del paquete con `@Order` antes de `ApiExceptionHandler`, como hace `AuthExceptionHandler`.
- Id inexistente o ajeno → 404 (el filtro `tenant` con `applyToLoadByKey` ya lo hace invisible).
- `@PreAuthorize`: escritura de consultorio, horarios y prestaciones `hasRole('ODONTOLOGO')`; lecturas y bloqueos `hasAnyRole('ODONTOLOGO','RECEPCION')`. `ADMIN_SAAS` no tiene consultorio → 403.

### D9. Auditoría
Acciones: `CONSULTORIO_ACTUALIZADO`, `HORARIOS_REEMPLAZADOS`, `PRESTACION_CREADA`, `PRESTACION_ACTUALIZADA`, `PRESTACION_DESACTIVADA`, `BLOQUEO_CREADO`, `BLOQUEO_ELIMINADO`. `datos` = estado previo (o el creado en las altas) como DTO, nunca la entidad. El seed del alta no se audita (es parte del registro).

### D10. Tests
Integración con MockMvc + Testcontainers (nunca H2). Se reutiliza la base de tests HTTP de auth: `AbstractAuthIntegrationTest` pasa a `public` (y sus helpers ya son `protected`) para extenderla desde `ar.turnos.consultorio`. El aislamiento de las entidades nuevas se prueba como `SillonAislamientoIntegrationTest` (sobre `AbstractTenantIsolationTest`) y por HTTP con dos consultorios. La validación pura de franjas se prueba unitaria.

## Risks / Trade-offs

- [C-10 olvida borrar `SinTurnosAfectados` → dos beans del puerto] → falla el arranque con un error claro; se anota en la ficha de C-10 vía handoff.
- [Topes superiores de reglas inventados] → documentados como suposición; ampliarlos es una migración nueva.
- [Convención hora local en request de bloqueos] → si C-10 elige otra, la API queda inconsistente; se guarda en engram y en el handoff.
- [Backfill en V6 inserta prestaciones en consultorios de desarrollo existentes] → solo hay entornos locales (DD-17); es el comportamiento deseado.
- [Lock pesimista sobre `consultorio` en `PUT` de horarios] → contención irrelevante (un odontólogo por consultorio).

## Migration Plan

`V6__configuracion.sql` corre al arrancar (Flyway). Rollback: no se editan migraciones fusionadas; si hiciera falta, una V nueva. Verificar con `SchemaMigrationsIntegrationTest`/`FlywayChecksumIntegrationTest` existentes.
