# Design

## Context

Ver `proposal.md` (Why). Estado actual del frontend, de C-02:

- `router.ts`: rutas con `path`, `layout` y `render` síncrono. `startRouter` devuelve `navigate`, que nadie fuera de `main.ts` puede usar todavía.
- `layouts.ts`: `layoutPublico` y `layoutPanel`, esqueletos sin mockup.
- `shared/api.ts`: cliente con CSRF y `ApiError`. Hoy un `POST` sin cookie `XSRF-TOKEN` sale sin header.
- `shared/dom.ts`: helper `el` y `mount`. La regla dura prohíbe `innerHTML` con datos.
- Estilos: `tokens.css` (design system) y `styles/base.css`. Los estilos de componentes (`btn`, `field`, `alert`, `card`, `spinner`) existen solo dentro del `<style>` de `design-system/components.html`.

Lo que entrega el backend (C-06, ver `openspec/specs/user-session`, `account-registration` y `password-recovery`):

- `POST /api/auth/registro` responde 202 siempre igual.
- `POST /api/auth/login` responde 200 con `UsuarioActualResponse` o 401 con "Email o contraseña incorrectos.".
- `GET /api/auth/me` responde 200 o 401.
- `POST /api/auth/logout` responde 204.
- `POST /api/auth/verificar-email {token}`.
- `POST /api/auth/verificar-email/reenviar` responde 202, 409 si ya está verificado, y es solo para `ODONTOLOGO`.
- `POST /api/auth/recuperar {email}` y `POST /api/auth/restablecer {token,password}`.
- Los tokens rechazados responden 400 con `type` `urn:turnos:error:token-vencido` o `token-invalido`.
- Los emails apuntan a `/verificar-email?token=` y `/recuperar?token=`.
- La cookie `XSRF-TOKEN` la emite la cadena con sesión (por ejemplo un `GET /api/auth/me`, aunque responda 401), no la cadena de rutas públicas del paciente.

## Goals / Non-Goals

**Goals:**
- Las cuatro páginas de auth y el shell del panel sobre la base de C-02, sin dependencias nuevas.
- Un único punto para el manejo de 401, 403 y CSRF en `api.ts`.
- Dejar a C-09, C-13, C-18 y C-22 un contrato simple para colgar su sección del shell.

**Non-Goals:**
- Caché del usuario actual o estado global reactivo.
- Validación del cliente más allá de lo que exige el spec. El servidor sigue siendo la fuente de verdad.
- Internacionalización: el texto queda en español fijo.

## Decisions

### D1. Navegación accesible desde las páginas
`router.ts` pasa a exportar `navegar(to, { reemplazar?: boolean })`, que funciona después de `startRouter`, y el `navigate` existente la usa por dentro. `reemplazar` usa `history.replaceState`, que necesitan el guard, la redirección de `/panel` y el login.
- *Alternativa*: pasar el router por parámetro a cada `render`. Se descartó porque obliga a cambiar la firma de `Route` y todos los tests de C-02, y no suma nada.

### D2. Render asíncrono sin cambiar el router
`render` sigue síncrono: devuelve un contenedor con el estado de carga y lo completa cuando resuelve la request (guard, verificación de token). Así no hay que tocar `startRouter`. Para no pintar sobre una vista que el usuario ya abandonó, cada render asíncrono verifica que su contenedor siga conectado (`isConnected`) antes de montar.

### D3. Guard sin caché
Cada ruta `/panel/*` llama a `GET /api/auth/me` al renderizar. Es una request liviana por navegación y evita invalidar caché en el login, el logout, el 401 o la verificación.
- *Alternativa*: guardar el usuario en memoria. Se descartó por ahorrar poco y por el riesgo de mostrar datos viejos después de verificar el email o de cambiar de cuenta.

### D4. Una sola ruta para el panel
Se registran `/panel` (redirige a `/panel/agenda`) y `/panel/:seccion`. Un catálogo `SECCIONES` define `{ slug, titulo, roles, render? }`. Si la sección no tiene `render`, muestra "Disponible pronto". Un slug desconocido muestra la vista de página no encontrada dentro del shell. Los changes siguientes solo agregan `render` a su entrada.
- El shell reemplaza a `layoutPanel` para estas rutas: la ruta usa un layout identidad y el shell arma su propio header, navegación y `<main>`. `layoutPanel` se elimina porque no queda en uso.

### D5. 401 y 403 en `api.ts` con un hook
`api.ts` expone `alSesionVencida(fn)`. `main.ts` registra una función que navega a `/login?volver=<ruta>&vencida=1`. El hook se dispara solo ante un 401 de una ruta que **no** empieza con `/api/auth/`: el 401 del login es un error de credenciales y el del `me` lo maneja el guard. El `ApiError` se sigue rechazando igual, para que la pantalla corte su flujo.
- El 403 no necesita código nuevo: ya llega como `ApiError` con `status` 403. Las pantallas lo muestran con el `detail`, o con "No tenés permiso para esta acción." si no viene `detail`.
- *Alternativa*: que `api.ts` importe el router. Se descartó porque acopla el cliente HTTP a la navegación y complica sus tests.

### D6. Bootstrap del CSRF
Si una request que modifica no encuentra la cookie, `api.ts` hace una sola vez `fetch('/api/auth/me')` e ignora su resultado. Comparte la promesa en curso entre requests concurrentes y después relee la cookie. Se eligió `me` porque pasa por la cadena con CSRF y existe siempre. `/api/health` no sirve porque pasa por la cadena sin sesión.

### D7. Destino `volver` seguro
`destinoSeguro(volver)` acepta solo valores que, resueltos con `new URL(volver, location.origin)`, mantienen el mismo origen y cuyo `pathname` es `/panel` o empieza con `/panel/`. Con `//otro.example`, `https://…` o `/registro`, devuelve `/panel`. Tiene test unitario propio.

### D8. Tokens fuera de la URL
`/verificar-email` y `/recuperar` leen `token` de `location.search` y lo quitan enseguida con `history.replaceState(null, '', location.pathname)`. El token queda solo en memoria de la vista. Nunca se loguea ni se pone en un mensaje.

### D9. Helper de formularios compartido
`shared/form.ts` resuelve lo que repiten las cuatro páginas:
- Crear un campo con etiqueta, input, hint y error (`aria-describedby`, `aria-invalid`).
- Mostrar los `errors` de un `ApiError` en sus campos y enfocar el primero.
- La alerta general con `role="alert"`.
- El estado ocupado del botón (`disabled`, `aria-busy` y spinner).

Lo que la API devuelve como `field` se mapea al `name` del input. Los nombres coinciden con los DTO: `nombreConsultorio`, `nombre`, `email` y `password`.

### D10. Hoja de componentes del frontend
Se crea `frontend/src/styles/components.css` con las reglas de `btn`, `field`, `input`, `alert`, `card`, `spinner` y `avatar` tomadas de `design-system/components.html`. Solo usa variables de `tokens.css`: los hex sueltos que hoy tiene ese archivo, como `#f2bdb7`, se reemplazan por el token más cercano. Se suman las clases nuevas del shell (`shell`, `shell__nav`, `shell__user`, `empty-state`) y de auth (`auth-card`). `npm run check:reglas` sigue pasando.
- *Alternativa*: importar `components.html` de alguna forma. No es posible sin parsear HTML. Mover el CSS al design system sería un cambio de revisión del sistema y no hace falta para este change.

### D11. Rol en español
`ODONTOLOGO` se muestra como "Odontóloga/o", `RECEPCION` como "Recepción" y `ADMIN_SAAS` como "Administración". El texto vive en un mapa dentro del shell.

### D12. Navegación móvil
Por debajo de 1024 px, el botón "Menú" (`aria-expanded`, `aria-controls`) alterna la clase `is-open` en la navegación. Se cierra al hacer clic en un enlace (el router ya re-renderiza el shell entero) y con Escape. No hay trampa de foco: es un disclosure, no un diálogo modal.

## Risks / Trade-offs

- [Un `GET /api/auth/me` extra antes del primer POST sin cookie] → solo ocurre una vez por pestaña, porque después la cookie queda.
- [Re-render completo del shell en cada navegación] → aceptable con cinco secciones. Si una sección pesada lo sufre, el change de esa sección puede optimizar.
- [El rate limit de auth (429) también cuenta el `GET /api/auth/me` del guard, si el limitador cubre `me`] → **verificar en el apply** qué rutas cuenta `LimiteTasaAuthFilter`. Si cuenta `me`, documentarlo en el handoff como pregunta para el backend. No cambiar el backend en este change.
- [Sin tests de integración contra el backend real en el frontend] → tests unitarios con `fetch` simulado más verificación manual en el navegador contra `bootRun` local, sin Docker.

## Migration Plan

Sin migración de datos. Las rutas de muestra `/` y `/panel` de C-02 se reemplazan. `/` queda como landing mínima con enlaces a `/login` y `/registro` hasta que se defina la landing. El rollback es revertir el PR.

## UI Mockups

- Design system revision: 1
- Decision: yes (2026-11-29)
- Mockups: `openspec/changes/c-07-auth-ui-panel-shell/mockups/`
- Approval: approved (2026-11-29, by user)
- Preview: rendered (2026-11-29, `mockups/previews/`, 390×844 y 1440×900 con Edge headless)
- Visual verify: passed (2026-11-29): contra el backend local (`bootRun` + PostgreSQL nativo) en el navegador integrado; capturas en `mockups/verify/` (login, registro, recuperar a 390 y 1440; panel 1440, 390 y menú; sesión vencida, restablecer, link usado y verificación inválida). Coinciden con los mockups aprobados. Sin errores de consola salvo los 4xx esperados que el navegador registra. Sin comparar en vivo: `panel-estados` (carga, ADMIN_SAAS, 403), cubiertos por tests.
