# Tasks

> Gate cumplido: mockups aprobados el 2026-11-29 (design system revisión 1). Los mockups aprobados (`mockups/*.html` y `mockups/previews/`) son criterio de aceptación de los grupos 3 a 5.

## 1. Base compartida

- [x] 1.1 Crear `frontend/src/styles/components.css` con `btn`, `field`, `input`, `alert`, `card`, `spinner`, `avatar`, `empty-state`, `auth-card` y `shell` usando solo tokens (design D10), e importarla en `main.ts`. Verificar con `npm run check:reglas` y `npm run build`.
- [x] 1.2 Exportar `navegar(to, { reemplazar })` desde `router.ts` (D1). Agregar en `router.test.ts` casos para `reemplazar` (no suma entrada al historial) y verificar con `npm test`.
- [x] 1.3 Crear `shared/form.ts` (D9): campo con etiqueta, error por campo, alerta general y botón ocupado. Testear en `form.test.ts` `aria-invalid`, el foco al primer error y el doble clic bloqueado.

## 2. Cliente de la API

- [x] 2.1 Bootstrap del CSRF en `api.ts` (D6, spec `frontend-api-client`). Reemplazar el test "POST sin cookie" por los escenarios nuevos: obtiene la cookie y envía el header, comparte la promesa entre requests concurrentes y sale sin header si el servidor no la deja. Verificar con `npm test`.
- [x] 2.2 Agregar `alSesionVencida` en `api.ts` (D5). Tests: un 401 de `/api/turnos` dispara el hook; un 401 de `/api/auth/login` o `/api/auth/me` no lo dispara; un 403 rechaza sin dispararlo.
- [x] 2.3 Crear `destinoSeguro` (D7) con tests para `/panel/pacientes`, `/panel`, `//otro.example`, `https://otro.example`, `/registro` y `null`.

## 3. Páginas de autenticación (spec `auth-pages`)

- [x] 3.1 `/login`: formulario, `volver`, aviso de sesión vencida (`vencida=1`), 401 que vacía la contraseña, 429 en alerta y redirección si ya hay sesión. Tests con `fetch` simulado para cada escenario del spec.
- [x] 3.2 `/registro`: cuatro campos, validación de 10 caracteres, errores 400 por campo, mensaje de éxito idéntico y redirección si ya hay sesión. Tests de los escenarios.
- [x] 3.3 `/verificar-email`: el token se quita de la URL (D8), estados de carga, éxito, vencido, inválido y sin token. Tests que comprueban la URL final y cada mensaje.
- [x] 3.4 `/recuperar`: pedido sin token, restablecimiento con token, confirmación distinta y link vencido. Tests de los escenarios y de que el token no queda en la URL.
- [x] 3.5 Reemplazar la ruta de muestra `/` por una landing mínima con enlaces a `/login` y `/registro`, y registrar las rutas nuevas en `main.ts`. Verificar abriendo cada ruta con `npm run dev`.

## 4. Shell del panel (spec `panel-shell`)

- [x] 4.1 Guard y rutas `/panel` y `/panel/:seccion` con el catálogo `SECCIONES` (D3, D4). Tests: sin sesión redirige con `volver` y reemplaza el historial, `/panel` va a `/panel/agenda` y un slug desconocido muestra "no encontrada".
- [x] 4.2 Navegación por rol con `aria-current`, aviso de permiso para `RECEPCION` en Reportes, "Disponible pronto", usuario, rol en español (D11) y consultorio. Tests por rol.
- [x] 4.3 Logout, también cuando la API falla. Aviso de email sin verificar con reenvío (202 y 409) y vista de cuenta `ADMIN_SAAS`. Tests de cada escenario.
- [x] 4.4 Menú móvil por debajo de 1024 px (D12): `aria-expanded`, cierre al navegar y con Escape. Test del disclosure.
- [x] 4.5 Registrar `alSesionVencida` en `main.ts` para navegar a `/login?volver=…&vencida=1`. Eliminar `layoutPanel` si queda sin uso. Verificar con `npm test`, `npm run build` y `npm run check:reglas`.

## 5. Verificación integral

- [x] 5.1 Revisar `LimiteTasaAuthFilter` para saber si cuenta `GET /api/auth/me` (riesgo de design). Anotar el resultado en el handoff.
- [x] 5.2 Recorrido manual contra el backend local (`bootRun` con PostgreSQL nativo, Mailpit si está disponible, sin Docker): registro, link de verificación, login, panel, logout, recuperación y sesión vencida. Anotar lo que no se pudo probar.
  - Hecho el 2026-11-29 sin Mailpit: los links de verificación y recuperación se tomaron de la outbox local (`notificacion.payload`). Todo OK, incluido reenvío (202), token inválido, link de recuperación reusado y sesión vencida (sesión borrada en `spring_session`).
- [x] 5.3 Verificación visual: capturar cada pantalla a 390×844 y 1440×900 en `mockups/verify/`, compararla con el mockup aprobado, revisar errores de consola y requests fallidas, y registrar `Visual verify` en `design.md`.
- [x] 5.4 Escribir el handoff `knowledge-base/entrega/C-07.md`: qué se hizo, cómo se verificó, cómo cuelga una sección del shell (para C-09, C-13 y C-23) y decisiones abiertas.

## Workflow follow-up

- PR `feat(C-07): …` con la plantilla. Revisa el responsable de C-09.
- Al fusionar: marcar `[x]` en `CHANGES.md` y registrar la evidencia de uso según active-delivery antes de archivar.
- Corregir el estado de C-06 en `CHANGES.md` (sigue `[ ]` aunque el PR #11 está fusionado), si nadie lo hizo antes.
