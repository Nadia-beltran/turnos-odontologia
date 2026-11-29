# Design

## Context

Lo que ya existe y se reutiliza tal cual:

- `TurnoService.crear(pacienteId, prestacionId, inicio, origen, esSobreturno)` (C-10/C-12): toma el lock del sillón, inserta, traduce la exclusión a `HorarioOcupadoException`, audita, emite el token y encola `RESERVA_CONFIRMADA`. El handoff de C-12 exige crear turnos solo por aquí y no emitir otro token ni otro email. Una `HorarioOcupadoException` deja la transacción marcada para rollback.
- `DisponibilidadService.calcular(consultorio, prestacion, desde, hasta)` (C-11): inicios libres (`List<Instant>`) según RN-AG-04/05. No valida que la prestación sea reservable ni re-verifica al confirmar: eso es de C-14.
- `PacienteService.buscarPorDni`, `alta` y `actualizarContacto` (auditan); `Dni.normalizar` (RN-PA-02).
- `NotificacionService.encolar(tipo, destinatario, payload, programadaPara)`.
- `LimiteTasaAuthFilter` (C-06): Bucket4j en memoria por IP, solo para `/api/auth/**`.
- `SecurityConfig`: una cadena sin sesión ni CSRF para una lista fija de rutas y otra con sesión para el resto.
- `Consultorio` es la raíz del tenant (sin filtro); tiene `estado`, `plan`, `zonaHoraria` y `horasRecordatorio`. "Verificado" es `estado = ACTIVO` (RN-AU-02); no hace falta otro dato.
- `TurnosExceptionHandler` cubre `ar.turnos.turnos` (y por prefijo, `ar.turnos.turnos.publico`) y responde el 409 de horario ocupado con `sobreturnoPosible`, que no aplica al paciente.

## Goals / Non-Goals

**Goals:**
- Los cuatro endpoints públicos con las reglas RN-RE-01..05, RN-MT-02/03, RN-PL-01 y RN-SG-05, reutilizando los servicios existentes.
- Sin migraciones ni dependencias nuevas.

**Non-Goals:**
- `RECORDATORIO` (diferido a C-15 por decisión del usuario: se programa y se descarta en conjunto), gestión por token, lista de espera, pantallas, CAPTCHA, IP real detrás del proxy (C-03).
- Gestión por token, lista de espera, pantallas, CAPTCHA, IP real detrás del proxy (C-03).

## Decisions

**D1. Paquete `ar.turnos.turnos.publico`.** `ReservaPublicaController` (las 4 rutas), `ReservaPublicaService` (lecturas y reserva), DTOs `record` con Bean Validation y excepciones propias (`ConsultorioNoDisponibleException`, `ApellidoNoCoincideException`, `LimiteTurnosDniException`, `HorarioNoDisponibleException`). Vive bajo `turnos` porque usa `TurnoService` y la proyección de turnos sin crear ciclos de paquetes.

**D2. Slug y tenant.** El controller resuelve el consultorio con `ConsultorioRepository.findBySlug` (nuevo; `Consultorio` no tiene filtro) o responde 404, y ejecuta cada llamada al servicio dentro de `TenantContext.ejecutarCon(consultorio.getId(), …)`, de modo que la transacción y el filtro de Hibernate se abren ya con el tenant. Ningún DTO tiene `consultorioId` (RN-MT-02). Una prestación de otro consultorio no se encuentra por el filtro → 404.

**D3. Reserva en una sola transacción** (`ReservaPublicaService.reservar`), en este orden:
1. `aceptaReservas(consultorio)`: `estado == ACTIVO` y, si el plan es `GRATUITO`, turnos `ONLINE` creados desde el inicio del mes local `<` límite configurado. Si no → `ConsultorioNoDisponibleException` (409 con contacto).
2. Prestación activa y `reservableOnline` → si no, 404.
3. Re-verificación (RN-RE-05): el `inicio` debe estar en `disponibilidad.calcular(c, p, diaLocal, diaLocal)`; si no → `HorarioNoDisponibleException`.
4. Paciente: `buscarPorDni`; si existe, compara apellidos normalizados (D6): distinto → `ApellidoNoCoincideException` (422); igual → `actualizarContacto` con el email y teléfono nuevos, conservando nombre, apellido y fecha de nacimiento guardados. Si no existe → `alta`.
5. Límite por DNI (RN-RE-03): `TurnoRepository.countActivosFuturosOnline(pacienteId, ahora)` `>= 2` → `LimiteTurnosDniException` (422).
6. `TurnoService.crear(pacienteId, prestacionId, inicio, ONLINE, false)`.
Cualquier rechazo revierte también la actualización del contacto.

**D4. 409 con alternativas.** El controller captura `HorarioNoDisponibleException` y `HorarioOcupadoException` (la transacción ya se revirtió) y abre otra, de solo lectura, para calcular alternativas: `calcular(c, p, dia, dia + 7)`, sin el inicio pedido, las primeras 5. Responde `ProblemDetail` `type: /problems/horario-ocupado` con la propiedad `alternativas` (lista de inicios, formato D5). Capturarlo en el controller evita que lo tome `TurnosExceptionHandler` con `sobreturnoPosible`.

**D5. Fechas como `OffsetDateTime` en la zona del consultorio**, en la disponibilidad, en `alternativas` y en el `inicio` del POST (el cliente devuelve el valor que recibió). Es inequívoco en un cambio de horario, a diferencia del `LocalDateTime` del panel (C-12). Se compara como `Instant`.

**D6. Apellido normalizado**: `Normalizer` NFD, sin marcas diacríticas, minúsculas (`Locale.ROOT`), espacios recortados y colapsados. Función estática pura con test unitario.

**D7. Errores** (handler `@RestControllerAdvice(assignableTypes = ReservaPublicaController.class)`, precedencia mayor que `TurnosExceptionHandler`): 404 slug o prestación; 400 validación (Bean Validation y `DniInvalidoException`, con detalle por campo); 409 `/problems/horario-ocupado` con `alternativas`; 409 `/problems/reservas-no-disponibles` con `contacto {telefono, email}`; 422 `/problems/contactar-consultorio` con `contacto`; 422 `/problems/limite-turnos-dni`; 429 desde el filtro.

**D8. Límite de tasa en `shared/ratelimit`.** `LimiteTasaAuthFilter` se mueve a `shared/ratelimit/LimiteTasaFilter` y recibe un `RequestMatcher` además de capacidad y ventana (mismo cuerpo, mismo 429). Tres instancias, cada una con sus baldes:
- `/api/auth/**`: igual que hoy (`app.auth.limite-tasa.*`), registrada en `AuthConfig`.
- `POST /api/public/c/*/reservas`: `app.public.limite-tasa.reservas` (10 / `PT1H`).
- `GET /api/public/**`: `app.public.limite-tasa.consultas` (60 / `PT1M`).
Las dos públicas se agregan en la cadena sin sesión de `SecurityConfig`, que suma `/api/public/**` a su `securityMatcher` (sin sesión ni CSRF: no hay cookie que proteger). Se mantiene el atajo documentado de IP del socket hasta C-03.

**D9. Límite del plan configurable**: `app.plan.gratuito.reservas-online-mes` (por defecto 100, provisional hasta PA-01). Cuenta `turno.origen = ONLINE` con `created_at >=` inicio del mes calendario en la zona del consultorio (cualquier estado: un turno cancelado ya consumió el email). `PAGO` sin límite. Lo usan `GET /c/{slug}` (`aceptaReservas`) y la reserva.


**D10. Auditoría**: sin sesión, `ActorSesionProvider` devuelve `SISTEMA`; `TurnoService` ya audita `TURNO_CREADO` con `origen: ONLINE` y la IP, y `PacienteService` el alta o la actualización. No se agrega un actor "paciente".

## Risks / Trade-offs

- **Carrera del límite por DNI**: dos reservas simultáneas del mismo DNI podrían pasar ambas el conteo antes del insert y dejar 3 turnos. Las altas se serializan por el lock del sillón, pero el conteo ocurre antes. Riesgo bajo (antiabuso, no integridad). Atajo aceptado: `shortcut:` en el código; si hiciera falta, contar después de tomar el lock.
- **Rate limit en memoria**: se pierde al reiniciar y no se comparte entre instancias (v1 corre una sola).
- **Límite del plan aproximado**: el conteo no bloquea; dos reservas en el último cupo pueden superar el límite por una. Aceptable para un límite comercial.
- **Tests de integración solo en CI**: en local se omiten (sin Docker); la carrera concurrente y el 429 se verifican en `backend.yml`.

## Decisions of the review (resolved)

1. Límite del plan gratuito (PA-01): propiedad configurable, por defecto 100 reservas online por mes; cuenta solo turnos `ONLINE`.
2. Límite de tasa por IP: 10 reservas por hora y 60 consultas por minuto, configurables, Bucket4j, filtro movido a `shared/ratelimit`.
3. Recordatorio: fuera de C-14, se difiere a C-15 (programar y descartar juntos).
4. 409 con hasta 5 alternativas en 7 días como `OffsetDateTime`; `PENDIENTE_VERIFICACION` igual que suspendido (200 con `aceptaReservas: false`); 422 para apellido y límite por DNI, 409 para estado, plan y horario.
5. Sin migración Flyway; la carrera del mismo DNI queda aceptada como atajo (`// shortcut: <límite>, <cuándo mejorar>`).
