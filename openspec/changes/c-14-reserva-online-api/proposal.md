# Proposal

## Why

El consultorio ya opera su agenda (C-12) y la disponibilidad se calcula en un único lugar (C-11), pero el paciente todavía no puede reservar solo. La reserva online sin cuenta es el núcleo del producto (US-030, US-031) y el siguiente paso del camino crítico: sin ella no hay C-16 (pantallas del paciente) ni lista de espera útil.

## What Changes

- API pública sin sesión, con el consultorio resuelto **solo** por el slug (RN-MT-02):
  - `GET /api/public/c/{slug}`: datos públicos del consultorio y si acepta reservas.
  - `GET /api/public/c/{slug}/prestaciones`: prestaciones activas y reservables online (RN-RE-02).
  - `GET /api/public/c/{slug}/disponibilidad?prestacion=&desde=&hasta=`: inicios libres, reutilizando `DisponibilidadService` (C-11).
  - `POST /api/public/c/{slug}/reservas`: crea un turno `ONLINE` vía `TurnoService.crear` (hereda lock por sillón, auditoría, token y `RESERVA_CONFIRMADA`).
- Reglas de la reserva: datos obligatorios y DNI válido (RN-RE-01), apellido que debe coincidir con el DNI existente y actualización de email y teléfono (RN-RE-04), máximo 2 turnos futuros activos online por DNI (RN-RE-03), re-verificación del horario al confirmar con 409 y horarios alternativos (RN-RE-05).
- Rechazo de reservas si el consultorio no está `ACTIVO` (suspendido o sin verificar: RN-MT-03, RN-AU-02) o superó el límite mensual del plan gratuito, configurable por propiedad (RN-PL-01, valores pendientes de PA-01).
- Límite de tasa por IP con Bucket4j en `/api/public/**` (RN-SG-05): 10 reservas por hora y 60 consultas por minuto. El filtro de C-06 se mueve a `shared/ratelimit/` y se parametriza para servir a ambos usos (sin cambio de comportamiento en `/api/auth/**`).
- Sin migraciones: no hace falta ninguna columna ni constraint nuevo.

Fuera de alcance: pantallas (C-16), gestión por token (C-15), lista de espera (C-17), CAPTCHA (PA-10), cabeceras reenviadas detrás del proxy (C-03).

Fuera de alcance por decisión del usuario: el email `RECORDATORIO` de la ficha C-14 (RN-NO-02, DD-12) se difiere a C-15, que programa y descarta recordatorios en conjunto. C-14 solo encola `RESERVA_CONFIRMADA`, que ya encola `TurnoService.crear`.

## Capabilities

### New Capabilities
- `online-booking`: reserva pública sin cuenta por slug: consulta del consultorio, prestaciones y disponibilidad, alta de la reserva con sus reglas (DNI, apellido, límite por DNI, límite del plan, estado del consultorio), 409 con alternativas y límite de tasa de las rutas públicas.


## Impact

- Código nuevo en `backend/src/main/java/ar/turnos/turnos/publico/` (controller, servicio, DTOs, excepciones y handler) y `backend/src/main/java/ar/turnos/shared/ratelimit/` (filtro movido desde `auth/`).
- Cambios menores: `SecurityConfig` (rutas `/api/public/**` en la cadena sin sesión y su filtro de tasa), `AuthConfig` (usa el filtro movido), `ConsultorioRepository.findBySlug`, `PrestacionRepository` (reservables activas), `TurnoRepository` (conteos por DNI y por mes), `application.yml` (`app.public.limite-tasa.*`, `app.plan.gratuito.*`).
- Sin dependencias nuevas (Bucket4j ya está en `build.gradle`). Sin migraciones.
- Governance ALTO: la propuesta se revisa antes de implementar.
