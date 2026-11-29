# Proposal

## Why

La API de cuentas y sesión (C-06) ya está fusionada, pero el frontend todavía no tiene cómo registrarse, entrar, verificar el email ni recuperar la contraseña, y `/panel` es una vista de muestra sin protección. Sin estas pantallas y el shell del panel no se pueden construir las pantallas de configuración (C-09), agenda (C-13) ni administración (C-23).

## What Changes

- Páginas públicas `/registro`, `/login`, `/verificar-email` y `/recuperar` contra `/api/auth/*`, con estados de carga, error por campo y error general.
  - `/verificar-email?token=…` y `/recuperar?token=…` son los destinos de los links que ya envían los emails de C-06.
  - El token se quita de la barra de direcciones apenas se lee.
- Shell del panel para `ODONTOLOGO` y `RECEPCION`:
  - Navegación con Agenda, Pacientes, Lista de espera, Reportes y Configuración. Reportes se oculta para `RECEPCION` según la matriz RBAC.
  - Nombre del usuario y del consultorio, y cierre de sesión.
  - Aviso de email sin verificar, con reenvío del link (solo `ODONTOLOGO`).
  - Cada sección muestra un estado "en construcción" hasta que llegue su change.
- Guard de ruta: toda ruta `/panel/*` consulta `GET /api/auth/me`. Sin sesión, redirige a `/login?volver=<ruta>`. Después del login vuelve a esa ruta, solo si es interna del panel.
- Cliente de la API (`api.ts`):
  - Si una request que modifica no encuentra la cookie `XSRF-TOKEN`, primero la obtiene con un `GET` y después envía el header. Hoy esa request sale sin header y el servidor la rechaza con 403. **BREAKING** respecto del escenario actual "POST sin cookie" del spec.
  - Un 401 de una ruta fuera de `/api/auth/` (sesión vencida) lleva al login conservando la ruta.
  - Un 403 se muestra como "no tenés permiso" sin cerrar la sesión.
- Una cuenta `ADMIN_SAAS` que entra al panel ve un aviso de que su panel llega en C-23. No se le muestra el shell del consultorio.
- Estilos de componentes extraídos de `design-system/components.html` a una hoja del frontend, usando solo tokens.

Fuera de alcance:

- Contenido real de las secciones del panel (C-09, C-13, C-18, C-22).
- Invitación de recepción (US-005, condicional PA-04).
- Panel `ADMIN_SAAS` (C-23).
- Landing `/` definitiva.
- Cambios en el backend.

## Capabilities

### New Capabilities
- `auth-pages`: pantallas públicas de registro, inicio de sesión, verificación de email y recuperación de contraseña, y sus estados.
- `panel-shell`: estructura del panel del consultorio: guard de sesión, navegación por rol, usuario actual, cierre de sesión, aviso de verificación y manejo de sesión vencida o permiso denegado.

### Modified Capabilities
- `frontend-api-client`: una request que modifica sin cookie `XSRF-TOKEN` obtiene primero la cookie en lugar de salir sin header.

## Impact

- **Código**:
  - `frontend/src/pages/auth/` y `frontend/src/pages/panel/` (nuevos).
  - `frontend/src/shared/api.ts` y sus tests.
  - `frontend/src/main.ts` (rutas), `frontend/src/layouts.ts` y `frontend/src/styles/`.
- **API**: solo consume endpoints existentes de C-06:
  - `POST /api/auth/registro`, `/login`, `/logout`, `/verificar-email`, `/verificar-email/reenviar`, `/recuperar` y `/restablecer`.
  - `GET /api/auth/me`.
- **Dependencias**: ninguna nueva.
- **Gate**: requiere mockups aprobados (`mockups/`) antes de implementar (design system revisión 1, `system-and-mockups`).
- **Roadmap**: desbloquea C-09 y C-23. La ficha queda reasignada a m1.
