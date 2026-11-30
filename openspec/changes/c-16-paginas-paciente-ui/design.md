# Design

## Context

C-02 dejó el router con History API, `layoutPublico` y el cliente `api()`; C-07 sumó `shared/form.ts` (`campo`, `alerta`, `alEnviar`) y `shared/dom.ts` (`el`, `mount`); C-13 tiene `pages/panel/agenda/fechas.ts` con helpers puros de fechas que respetan el desplazamiento del consultorio. C-14 y C-15 exponen la API pública. Los mockups aprobados (2026-11-30) están en `mockups/`. Reglas duras: TypeScript estricto, sin `any`, sin `innerHTML`, sin frameworks, solo tokens, sin pantalla sin mockup.

## Goals / Non-Goals

**Goals:** reserva en 3 pasos y gestión por link fieles a los mockups, a 390 px primero; cubrir todos los estados de los mockups; tests de comportamiento con `fetch` simulado.
**Non-Goals:** inscripción en lista de espera y `/o/{token}` (C-18); cambios en el backend; header en un hosting (DD-17); prueba en un celular físico.

## Decisions

### D1. Ubicación y rutas
Código en `frontend/src/pages/publico/` (zona de la ficha): `comun.ts` (marco `.pub`, carga, errores, formatos), `reserva.ts` (`/c/:slug`) y `turno.ts` (`/t/:token`). Se registran en `rutas.ts` con el layout `sinLayout` de auth (cada página arma su propio encabezado, como en los mockups). `/c/:slug/lista-espera` queda para C-18; mientras tanto el enlace lleva a "Página no encontrada".

### D2. Un `main` por página y vistas como funciones
Cada página crea su `.pub` con un `main` (`tabindex=-1`, recibe el foco del router) y reemplaza su contenido con `mount` según el estado (`cargando`, `paso1`, `paso2`, `paso3`, `alternativas`, `confirmada`, `rechazo`…). Las vistas se montan solo si el `main` sigue conectado (patrón `montarSiSigue` de C-07). El estado del flujo (prestación, día, horario, datos) vive en variables de la clausura; los `Campo` del paso de datos se crean una sola vez y se reusan, así se conservan los valores al volver o tras un error.

### D3. Errores de negocio con propiedades extra
La API pone `contacto`, `alternativas` y `motivo` en el Problem Details, pero `ApiError` solo guardaba `status`, `title`, `detail`, `errors` y `type`. Se agrega `propiedades` (el resto de claves del JSON) como sexto parámetro opcional del constructor: cambio compatible, con test en `api.test.ts`. Las páginas deciden por `status` + `type` (p. ej. `/problems/horario-ocupado`), nunca por el texto.

### D4. Disponibilidad y fechas
La disponibilidad se pide en ventanas de 14 días desde hoy en la zona del consultorio (`hoyEn`), por debajo del máximo de 31 de la API; "Ver más días" pide la ventana siguiente. Los horarios se agrupan por `fechaDe` y se muestran con `horaDe` (texto con el desplazamiento del consultorio, sin convertir a la zona del navegador, RN-EX-02). La hora de fin se calcula sumando la duración de la prestación a la hora de inicio. Se reusan los helpers de `panel/agenda/fechas.ts` en lugar de duplicarlos.

### D5. Gestión del turno
`GET /api/public/turnos/{token}` decide la vista con `acciones`, no con cálculos del cliente: sin acciones → turno de solo lectura; `confirmar` sin `cancelar` → variante de menos de 24 h con contacto (la confirmación sigue disponible); las tres → vista completa. Un 409 `/problems/fuera-de-plazo` fuerza la variante de menos de 24 h con el contacto recibido. El token no se saca de la URL (a diferencia de C-07): hay que poder recargar la página.

### D6. Reprogramar reutiliza el selector de horarios
El selector de día y horario (días, horarios, ventanas) es una función de `comun.ts` usada por la reserva y por la reprogramación, que lo alimenta con `slug` y `prestacionId` de la respuesta de gestión. Tras reprogramar se muestra la respuesta (`ReprogramacionResponse`); el link anterior queda revocado, así que la página no ofrece más acciones y avisa del email nuevo.

### D7. Referrer
`<meta name="referrer" content="no-referrer">` en `index.html` (vale para toda la SPA, incluido el token de `/t/`) y `Referrer-Policy: no-referrer` en `server.headers` y `preview.headers` de Vite. Un test lee ambos archivos. No hay despliegue (DD-17), así que no se configura ningún hosting.

### D8. Estilos
Las clases de los mockups (`.steps`, `.days`, `.day`, `.slots`, `.slot`, `.turno-resumen`, `.opciones`, `.opcion`, `.pub`, `.pub__*`, `.back`, `.cargando`, `.btn--danger`, `.btn--ghost-danger` y el modificador tachado) pasan a `components.css` sin cambiar valores y solo con tokens. `.btn--danger` y `.btn--ghost-danger` ya existen en `components.css`; no se duplican. Escritorio: misma columna a 560 px y 4 columnas de horarios.

### D9. Accesibilidad
Botones de día y horario con `aria-pressed`; ocupados `disabled` con `aria-label`; el foco va al primer error del formulario, al botón seguro en la confirmación de cancelación y al `main` en cada cambio de vista; alertas con `role` según gravedad; objetivos táctiles de 44 px mínimo.

## Risks / Trade-offs

- C-15 no está fusionado: el PR de C-16 queda apilado sobre el de C-15.
- `/c/{slug}/lista-espera` no existe hasta C-18: el enlace cae en 404 por ahora.
- El header `Referrer-Policy` del servidor real depende del hosting futuro; hoy lo cubre la meta.
- La disponibilidad por ventanas de 14 días puede mostrar días sin horarios deshabilitados; es intencional (se ve el rango consultado).
- Se toca `shared/api.ts` (`ApiError.propiedades`) además de la zona de la ficha: cambio aditivo cubierto por tests.
- La verificación en un celular físico es manual y queda a cargo de la persona.
