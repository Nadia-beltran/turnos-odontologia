# Tasks

> Strict TDD: en cada par, el test (RED) va antes de la implementación (GREEN). Los tests de integración (MockMvc + Testcontainers) se omiten en local sin Docker y los valida el CI `backend.yml`; en local se verifica con `./gradlew test` en `backend/`. Los valores provisionales siguen las Open Questions de `design.md` hasta que la revisión (governance ALTO) diga otra cosa.

## 1. Límite de tasa compartido (D8)

- [x] 1.1 RED: test unitario de `shared/ratelimit/LimiteTasaFilter` (con un `RequestMatcher`): la request N+1 de una IP dentro de la ventana recibe 429 Problem Details y no sigue la cadena; otra IP pasa; una ruta que no coincide no consume. Verificar que falla por falta de la clase
- [x] 1.2 GREEN: mover `auth/LimiteTasaAuthFilter` a `shared/ratelimit/LimiteTasaFilter` con el matcher como parámetro y usarlo en `AuthConfig` para `/api/auth/**`. Verificar 1.1 en verde y `LimiteTasaIntegrationTest` (auth) sin cambios de comportamiento

## 2. Lecturas públicas por slug (D1, D2, D5, D9)

- [x] 2.1 RED: `ReservaPublicaApiIntegrationTest` (lecturas): `GET /api/public/c/{slug}` sin sesión 200 con contacto, zona y `aceptaReservas`; slug inexistente 404; `SUSPENDIDO`, `PENDIENTE_VERIFICACION` y plan gratuito en el límite (propiedad bajada a 2 en el test) → `aceptaReservas` falso; `PAGO` sin límite; `/prestaciones` solo activas y reservables; `/disponibilidad` con inicios `OffsetDateTime` de la zona, 404 con prestación no reservable o de otro consultorio, 400 con rango inválido o > 31 días, lista vacía si no acepta reservas; ninguna respuesta con DNI ni datos de pacientes
- [x] 2.2 GREEN: `ConsultorioRepository.findBySlug`; `PrestacionRepository` (activas y reservables, por nombre); `TurnoRepository.countOnlineCreadosDesde(desde)`; `app.plan.gratuito.reservas-online-mes: 100` en `application.yml`; `ReservaPublicaService` (lecturas y `aceptaReservas`), `ReservaPublicaController` con `TenantContext.ejecutarCon` y DTOs `record`; `/api/public/**` en la cadena sin sesión de `SecurityConfig`. Verificar 3.1 en verde (CI) y `EndpointsPublicosTest` sin regresiones

## 3. Reserva online (D3, D4, D6, D7)

- [x] 3.1 RED: test unitario de la normalización de apellido (`Gómez` = `GOMEZ` = ` gomez `; `Gómez` ≠ `Pérez`; espacios internos colapsados)
- [x] 3.2 GREEN: función estática pura de normalización en `turnos/publico`. Verificar 4.1 en verde
- [x] 3.3 RED: `ReservaPublicaApiIntegrationTest` (reserva): paciente nuevo → 201 sin DNI ni token en el cuerpo, paciente con DNI normalizado, turno `RESERVADO` `ONLINE` y `RESERVA_CONFIRMADA`; DNI o email inválido o campo faltante → 400 con detalle por campo; DNI existente con apellido de otra grafía → 201 y email y teléfono actualizados; apellido distinto → 422 `/problems/contactar-consultorio` con contacto, sin turno y paciente intacto; tercera reserva online futura del DNI → 422 `/problems/limite-turnos-dni` (un cancelado o uno cargado por el consultorio no cuentan); horario fuera de la disponibilidad → 409 `/problems/horario-ocupado` con hasta 5 `alternativas`; consultorio no `ACTIVO` o plan en el límite → 409 `/problems/reservas-no-disponibles` con contacto; prestación no reservable → 404; ningún caso rechazado deja notificaciones
- [x] 3.4 GREEN: `TurnoRepository.countActivosFuturosOnline(pacienteId, ahora)`; `ReservaPublicaService.reservar` en el orden de D3 (con `shortcut:` sobre la carrera del límite por DNI); cálculo de alternativas en transacción aparte; excepciones propias y handler `assignableTypes = ReservaPublicaController.class` con precedencia sobre `TurnosExceptionHandler`. Verificar 4.3 en verde (CI) y `./gradlew test` en local
- [x] 3.5 RED→GREEN: test de carrera concurrente (estilo `TurnoConcurrenciaIntegrationTest`): dos pacientes reservan el mismo inicio a la vez → exactamente un 201 y un 409 con `alternativas` sin ese inicio, un solo turno activo y una sola `RESERVA_CONFIRMADA`. Si falla, corregir en `reservar`/controller hasta verde

## 4. Límite de tasa público (D8)

- [x] 4.1 RED: test de integración con capacidades bajadas por propiedad: la reserva N+1 de una IP → 429 sin crear turno; la consulta N+1 → 429; otra IP → 200; las consultas no consumen el cupo de reservas
- [x] 4.2 GREEN: dos instancias de `LimiteTasaFilter` en la cadena pública de `SecurityConfig` (`POST /api/public/c/*/reservas` y `GET /api/public/**`) con `app.public.limite-tasa.reservas` (10/`PT1H`) y `.consultas` (60/`PT1M`). Verificar 5.1 en verde (CI)

## 5. Integración y cierre

- [x] 5.1 Extender `SinDatosSensiblesEnLogsIntegrationTest` (o equivalente) con una reserva pública: los logs no contienen DNI, email ni teléfono. Verificar en verde (CI)
- [x] 5.2 `./gradlew build` en verde en el CI del PR; en local `./gradlew test` en verde (integración omitida, anotado en el PR)
- [x] 5.3 Handoff `knowledge-base/entrega/C-14.md`: endpoints y contratos (409 con `alternativas`, 422, `aceptaReservas`) para C-16; propiedades nuevas; que el `RECORDATORIO` queda diferido a C-15 por decisión del usuario; decisiones de la revisión. Verificar que el archivo existe y cubre esos puntos

## Workflow follow-up

- PR a `main` con autorización de la persona; al fusionar, marcar `[x]` C-14 en `CHANGES.md`, evidencia de uso (active-delivery) y archivar el change.
