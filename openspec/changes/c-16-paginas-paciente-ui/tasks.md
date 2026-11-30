# Tasks

Strict TDD: por cada tarea, test que falla (RED), código mínimo (GREEN), segundo caso (TRIANGULATE) y refactor. Tests en `frontend/src/pages/publico/` con `servidor()` de `src/test/servidor.ts`.

## 1. Base compartida

- [x] 1.1 `ApiError.propiedades`: el resto de claves del Problem Details (test en `shared/api.test.ts`)
- [x] 1.2 Referrer: meta en `index.html` y `Referrer-Policy` en `server.headers` y `preview.headers` de `vite.config.ts` (test que lee ambos)
- [x] 1.3 Estilos de los mockups en `styles/components.css`, solo con tokens
- [x] 1.4 `publico/comun.ts`: marco `.pub`, carga, rechazo con contacto, link para llamar, agrupar horarios por día y selector de día y horario (tests de las funciones puras)

## 2. Reserva `/c/:slug`

- [x] 2.1 Carga del consultorio y las prestaciones; estados 404 y `aceptaReservas: false`
- [x] 2.2 Paso 1 (prestación) y paso 2 (día y horario, ventanas, sin horarios con enlace a la lista de espera)
- [x] 2.3 Paso 3 (datos): requeridos, errores 400 por campo, envío en curso y volver sin perder lo cargado
- [x] 2.4 Confirmación 201 y rechazos: 409 con y sin alternativas, 422 (apellido y tope), 409 sin reservas online, 429 y error de red

## 3. Gestión `/t/:token`

- [x] 3.1 Carga y resumen: reservado, confirmado, menos de 24 h, cerrado, link no válido (con y sin contacto) y error de red
- [x] 3.2 Confirmar (idempotente) y cancelar con pantalla de confirmación
- [x] 3.3 Reprogramar: selector, éxito, 409 de horario y 409 fuera de plazo

## 4. Integración y verificación

- [x] 4.1 Registrar `/c/:slug` y `/t/:token` en `rutas.ts` (test de router)
- [x] 4.2 `npm test`, `npm run check:reglas` y `npm run build` en verde
- [x] 4.3 Capturas a 390 px de los estados alcanzables por URL con una API simulada local, y revisión contra los mockups
- [x] 4.4 `openspec validate c-16-paginas-paciente-ui --strict`
- [x] 4.5 Handoff `knowledge-base/entrega/C-16.md` (sin marcar C-16 en `CHANGES.md`)
