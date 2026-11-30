# Proposal

## Why

La API de reserva online (C-14) y la de gestión del turno por link (C-15) ya existen, pero el paciente no tiene pantallas: `/c/{slug}` y `/t/{token}` caen en "Página no encontrada". Sin ellas no se puede reservar desde el celular ni confirmar, cancelar o reprogramar desde el email, que es lo que ataca el ausentismo (épicas 4 y 5). Además C-18 (lista de espera UI) depende de estas páginas.

## What Changes

- Página pública de reserva `/c/{slug}` en tres pasos (prestación, día y horario, datos), con confirmación final.
- Ante un 409 al reservar, muestra los horarios alternativos que devuelve la API; si no hay ninguno (o no hay horarios en el rango), enlaza a la lista de espera.
- Variantes de la reserva por error de negocio: 422 por apellido o tope de turnos, 429, consultorio sin reservas online (409 con contacto) y consultorio inexistente (404).
- Página de gestión `/t/{token}`: confirmar, cancelar (con pantalla de confirmación) y reprogramar (misma prestación, día y horario nuevos).
- Con menos de 24 h, "Confirmar asistencia" sigue disponible; cancelar y reprogramar se reemplazan por el contacto del consultorio (decisión de la aprobación del mockup).
- Pantalla de link no válido, con o sin contacto del consultorio, y pantalla de turno cerrado (sin acciones).
- `Referrer-Policy: no-referrer` para toda la app (meta en `index.html` y header del servidor de Vite), porque el token viaja en la URL.
- Estilos del paciente (pasos, días, horarios, resumen de turno, opción de prestación) pasados de los mockups aprobados a `components.css`, solo con tokens.

Fuera de alcance: la inscripción en la lista de espera y `/o/{token}` (C-18), el header en un hosting (DD-17: sin despliegue), la verificación visual en un celular físico (manual, a cargo de la persona).

## Capabilities

### New Capabilities
- `public-booking-page`: reserva online del paciente en `/c/{slug}`, con sus errores y alternativas.
- `appointment-management-page`: gestión del turno por link en `/t/{token}`, con el link no válido y la política de referrer.

### Modified Capabilities

## Impact

- Código nuevo: `frontend/src/pages/publico/` (reserva, turno, comunes y tests).
- Modificados: `frontend/src/rutas.ts`, `frontend/src/styles/components.css`, `frontend/index.html`, `frontend/vite.config.ts`.
- Sin cambios en el backend ni en otros changes. Consume `GET /api/public/c/{slug}` (+ `/prestaciones`, `/disponibilidad`), `POST /api/public/c/{slug}/reservas`, `GET /api/public/turnos/{token}` y `POST .../confirmar|cancelar|reprogramar`.
- Dependencia: C-15 está implementado pero aún no fusionado en `main`; el PR de C-16 queda apilado sobre el de C-15.
- Mockups aprobados: `openspec/changes/c-16-paginas-paciente-ui/mockups/` (2026-11-30).
