# Proposal

## Why

El `ADMIN_SAAS` existe desde C-06 (seed por variables de entorno), pero hoy entra y solo ve el aviso "Esta cuenta no administra un consultorio". Sin herramientas no puede cambiar el plan (RN-PL-02: el cambio de plan es manual en v1), suspender un consultorio (RN-MT-03) ni ver si la cuota diaria de email alcanza (KB 11: con unos 300 emails por día entran menos de 10 consultorios activos). C-23 es la última dependencia de C-24 (ensayo general) por el lado de la operación.

## What Changes

- API de administración, solo para el rol `ADMIN_SAAS`:
  - `GET /api/admin/consultorios`: lista de consultorios con solo datos del consultorio (nombre, slug, email de contacto, plan, estado, fecha de alta).
  - `PATCH /api/admin/consultorios/{id}`: cambia el plan (`GRATUITO` ↔ `PAGO`), suspende (`ACTIVO` → `SUSPENDIDO`) y reactiva (`SUSPENDIDO` → `ACTIVO`). Cada cambio efectivo queda en `auditoria` con el estado previo.
  - `GET /api/admin/metricas`: consultorios por estado, turnos por mes, emails enviados y fallidos por mes, y consumo de la cuota diaria de hoy.
- Lectura entre consultorios **explícita y acotada** (decisión D1 del design): una sola clase del módulo `admin` lee tablas de negocio de todos los consultorios, y solo con agregados (`count`). El módulo no usa `TenantContext.comoSistema(...)` y no lee tablas de pacientes ni de la ficha clínica.
- Tests de RN-SG-03: ningún endpoint de admin devuelve datos de pacientes ficticios cargados en la base, el `ADMIN_SAAS` sigue recibiendo 403 en las APIs de pacientes y agenda, y un test de código fuente impide que `admin/` use el modo sistema o lea tablas de pacientes.
- Página `/admin` (frontend): métricas arriba, tabla de consultorios con acciones de plan y estado, y confirmación antes de suspender. Mockup en `mockups/` con el formato de C-07; si hace falta aprobarlo queda como pregunta abierta.
- El `ADMIN_SAAS` que entra a `/panel` pasa a `/admin` en lugar de ver el aviso de cuenta sin consultorio (**cambio de comportamiento** del spec `panel-shell`).
- Sin migraciones: `consultorio.plan` y `consultorio.estado` ya existen (V2).

Fuera de alcance: modo solo lectura del panel para usuarios de un consultorio suspendido y exportación (RN-MT-03, RN-SG-04: no están en el scope de la ficha; ver preguntas abiertas), cobro automático (PA-02), límites del plan gratuito (PA-01), lectura de la auditoría por el admin (RBAC "Auditoría R": es de C-21/C-22), usuarios del consultorio (RBAC "Usuarios R": no está en la ficha).

## Capabilities

### New Capabilities
- `saas-administration`: administración de la plataforma por el `ADMIN_SAAS`: listado de consultorios, cambio de plan, suspensión y reactivación auditados, métricas agregadas de plataforma y cuota de email, sin acceso a datos de pacientes (RN-SG-03).
- `admin-page`: página `/admin` del frontend: guard por rol, métricas, tabla de consultorios y acciones con confirmación.

### Modified Capabilities
- `panel-shell`: el requisito "Cuenta sin consultorio" cambia: un `ADMIN_SAAS` en `/panel` va a `/admin` en lugar de ver el aviso.

## Impact

- **Backend, zona propia** (`backend/src/main/java/ar/turnos/admin/`): controller, servicio, DTOs, clase de lectura agregada y tests en `backend/src/test/java/ar/turnos/admin/`.
- **Frontend, zona propia** (`frontend/src/pages/admin/`): página, estilos solo con tokens y tests.
- **Fuera de zona** (cambios mínimos, listados en el design §Cambios fuera de zona):
  - `consultorio/Consultorio.java`: métodos `cambiarPlan`, `suspender` y `reactivar` (hoy solo existe `activar`).
  - `frontend/src/rutas.ts`: registrar las rutas de `/admin`.
  - `frontend/src/pages/panel/shell.ts` y `shell.test.ts`: redirigir al `ADMIN_SAAS` a `/admin`.
- **APIs nuevas**: `/api/admin/**` (con sesión y CSRF, cadena de seguridad existente).
- **Dependencias**: ninguna nueva.
- **CI**: los tests de integración corren solo en GitHub Actions (Testcontainers); en local, `./gradlew test` corre los unitarios y el test de código fuente.
