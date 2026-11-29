# Design

## Context

- **Shell (C-07)**: cada entrada de `SECCIONES` en `frontend/src/pages/panel/shell.ts` puede tener `render(usuario)`. El shell ya resuelve el guard, el rol y el título, y la pantalla devuelve su propio contenido con su `h1`. La ruta es `/panel/:seccion`, sin subrutas.
- **Router**: intercepta todo clic en un `<a>` interno y vuelve a renderizar la ruta completa. Eso incluye un enlace que solo cambia el `#`, y en el panel cada render repite el guard (`GET /api/auth/me`).
- **Helpers existentes**:
  - `shared/api.ts`: CSRF, `ApiError` con `errors` por campo, 401 y 403.
  - `shared/form.ts`: `campo`, `marcarError`, `erroresDeApi`, `alerta`, `ocupar`, `alEnviar` y `mensajeDe`.
  - `shared/dom.ts`: `el` y `mount`, sin `innerHTML`.
- **Estilos**: `styles/components.css` ya tiene `card`, `field`, `alert`, `empty-state`, `loading`, `btn` y `page-head`. `design-system/components.html` define `table-wrap`, `segmented` y `chip`, que todavía no pasaron al frontend.
- **Contrato de la API de C-08** (`openspec/specs/{clinic-profile,opening-hours,treatment-catalog,schedule-blocks}`):
  - `PUT /api/consultorio` reemplaza datos y reglas juntos.
  - `BloqueoResponse` trae los instantes con el desplazamiento del consultorio.
  - `TurnoAfectado.inicio` es un `Instant` en UTC.
  - `ConsultorioResponse.zonaHoraria` da la zona IANA.

## Goals / Non-Goals

**Goals:**
- Cumplir los requisitos de `specs/clinic-settings-pages` reusando los helpers de C-07, sin cambiar el backend.
- Una sola request de sesión al entrar a la sección: cambiar de pestaña no vuelve a pasar por el router.

**Non-Goals:**
- Aviso de cambios sin guardar al cambiar de pestaña o salir del panel. Las pestañas conservan lo editado mientras la página esté abierta (D2).
- Paginación o filtro de bloqueos pasados. Se listan todos.
- Componentes genéricos nuevos en `shared/` más allá de los que hoy se repiten.

## Decisions

### D1. Pestañas con botones y `history.replaceState`, no enlaces ni subrutas
Las pestañas son `<button role="tab">` dentro de un `role="tablist"`, con flechas izquierda y derecha según el patrón ARIA. Al activarlas se hace `history.replaceState(null, '', '#<pestaña>')`.
- **Por qué**: con un `<a href="#horarios">` el router renderizaría todo y repetiría el guard.
- **Alternativa descartada**: subrutas `/panel/configuracion/horarios`. Obligan a tocar `rutasPanel` y el spec `panel-shell`, y cada cambio de pestaña pasaría otra vez por el guard.
- `replaceState` no agrega entradas al historial, así que el botón atrás sale de la sección, como en el resto del panel.

### D2. Cada pestaña es un módulo que carga sus datos la primera vez que se muestra
Los módulos son `datos.ts`, `horarios.ts`, `prestaciones.ts`, `bloqueos.ts` y `reglas.ts` en `pages/panel/configuracion/`, y `index.ts` arma el `h1`, el tablist y los paneles. Cada panel se crea y carga la primera vez que se activa. Después solo se oculta con `hidden`, así que conserva lo editado.
- **Alternativa descartada**: cargar las cinco al entrar. Serían cuatro requests innecesarias para quien solo quiere copiar el link.

### D3. Datos y Reglas comparten un único `ConsultorioResponse` en memoria
`PUT /api/consultorio` exige datos y reglas juntos. `index.ts` guarda el último `ConsultorioResponse` recibido. Cada pestaña envía sus campos más los del otro grupo tomados de esa copia, y la actualiza con la respuesta del `PUT`. La zona horaria para Bloqueos también sale de ahí.
- **Por qué**: así una pestaña nunca pisa la otra con valores viejos.
- **Alternativa descartada**: un formulario único con datos y reglas. Mezcla la tarea frecuente (link) con la rara (reglas) y no coincide con la ficha.

### D4. Validación previa en el frontend solo de lo que el spec nombra
El frontend valida antes de enviar:
- Formato del slug (misma regex que el backend), requeridos y duración de 5 a 480 en múltiplos de 5.
- Rangos de las reglas, fin de bloqueo posterior al inicio, y franjas invertidas o superpuestas.

El resto lo valida la API, y sus 400 se muestran con `erroresDeApi`. El chequeo de superposición es una función pura `franjasInvalidas(franjas)`, testeada aparte. Compara horas `HH:MM` como strings, cosa que funciona porque tienen ancho fijo.

### D5. Fechas: mostrar la parte local del offset y formatear `Instant` con `Intl`
- **Bloqueos**: la API ya entrega `2026-12-25T00:00-03:00` en la zona del consultorio. Se muestran fecha y hora tomadas de esa cadena, sin convertir con la zona del navegador.
- **Alta**: se envía el valor de `<input type="datetime-local">` tal cual (`YYYY-MM-DDTHH:MM`), que es la hora local sin desplazamiento que espera la API.
- **Turnos afectados**: llegan en UTC y se formatean con `Intl.DateTimeFormat('es-AR', { timeZone: zonaHoraria })`.

### D6. Confirmaciones con `<dialog>` nativo
Desactivar una prestación y eliminar un bloqueo piden confirmación con un helper `confirmar(titulo, texto, textoAccion)` que usa `<dialog>.showModal()` y devuelve `Promise<boolean>`.
- **Por qué**: el `<dialog>` nativo ya trae foco atrapado, Escape y `::backdrop`, y se puede estilar con tokens.
- **Alternativa descartada**: `window.confirm`, que no respeta el design system y bloquea los tests.
- Si happy-dom no implementa `showModal`, los tests lo reemplazan con un stub.

### D7. Copiar link con `navigator.clipboard` y selección como respaldo
"Copiar link" usa `navigator.clipboard.writeText`. Si no está disponible o falla (contexto no seguro o permiso denegado), selecciona el texto de un `<input readonly>` que muestra el link y avisa "Seleccionamos el link: copialo con Ctrl+C.". La confirmación se anuncia en una región `aria-live`.

### D8. Solo lectura de Recepción por ausencia de controles
Para `RECEPCION`, Datos, Horarios, Prestaciones y Reglas muestran los valores como texto (`<dl>` o tabla) en lugar de inputs deshabilitados. Así no aparecen campos que parecen editables y el lector de pantalla no anuncia controles inútiles. El rol sale del `UsuarioActual` que el shell pasa a `render`.

### D9. Estilos nuevos salen del mockup a `components.css`
El CSS del mockup es el borrador. Al implementar se copian a `styles/components.css` solo las clases que se usan: `tabs`, `table-wrap`, `chip` neutro y de estado, filas de franjas y `dialog`. Todas usan tokens y `npm run check:reglas` lo verifica, igual que en C-07 (D10).

## Risks / Trade-offs

- [Lo editado sin guardar se pierde al salir de la sección] → Se acepta en v1 (Non-Goals). Cada pestaña tiene su propio botón de guardar y su confirmación.
- [Otro usuario edita datos o reglas mientras la pestaña está abierta y el `PUT` las pisa] → Se acepta en v1: la API no tiene control de versión. El riesgo es bajo, porque solo el odontólogo edita esos datos.
- [Lista de bloqueos larga con el tiempo] → `shortcut:` listar todos. Si molesta, filtrar los que ya terminaron con un "Ver anteriores".
- [`datetime-local` se ve distinto según el navegador] → Es el control nativo, accesible y sin dependencias. El mockup muestra el de Chromium.

## Migration Plan

Sin migración de datos ni cambios de API. La sección deja de mostrar "Disponible pronto" apenas se publica el frontend. El rollback es revertir el PR.

## UI Mockups

- Design system revision: 1
- Decision: yes (2026-11-29)
- Mockups: `openspec/changes/c-09-configuracion-consultorio-ui/mockups/`
- Approval: approved (2026-11-29, by user)
- Preview: rendered (2026-11-29, `mockups/previews/`, 390×844 y 1440×900 con Edge headless, más capturas largas)
- Visual verify: passed (2026-11-29). Se probó contra el backend local (`bootRun` con perfil `dev`, PostgreSQL nativo y `vite dev`) en el navegador integrado. Las capturas están en `mockups/verify/`: las cinco pestañas a 1440, y Prestaciones y Bloqueos a 390, sin desborde (`scrollWidth` 390). Coinciden con los mockups aprobados.
  - Se corrigió una diferencia menor: los contenedores vacíos sumaban `gap` entre "+ Nueva prestación" y la tabla. Se resolvió con `.panel-tab > :empty { display: none }`.
  - La consola solo muestra el 409 esperado del slug. Los `DELETE` 204 aparecen como `ERR_ABORTED` en el panel de red, pero la operación se aplicó (igual que el logout en C-07).
  - No se comparó en vivo: Recepción, porque no hay alta de usuarios de recepción hasta US-005. Los tests cubren esas vistas.

Hallazgo del mockup que pasa a la implementación: `.shell__main` necesita `min-width: 0`. Sin eso, la tira de pestañas con scroll horizontal ensancha la columna del shell y la página se desborda a 390 px (también aplica a C-13).
