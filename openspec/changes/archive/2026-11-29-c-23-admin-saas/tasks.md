# Tasks

## 0. Antes del apply

- [ ] 0.1 Registrar la respuesta del equipo a la pregunta abierta 1 (política de mockups) en `mockups/README.md` (`Approval: approved …` o `no requerido`). Si requiere aprobación y no está aprobado, el grupo 4 no empieza. Verificación: la línea `Approval` del README tiene fecha y quién decidió.

## 1. Entidad Consultorio (fuera de zona)

- [x] 1.1 Agregar a `consultorio/Consultorio.java` `cambiarPlan(PlanConsultorio)`, `suspender()` (exige `ACTIVO`) y `reactivar()` (exige `SUSPENDIDO`), con una excepción de transición inválida. Verificación: test unitario de las transiciones válidas e inválidas, en `./gradlew test` local.

## 2. API de administración (backend `admin/`)

- [x] 2.1 DTOs `ConsultorioAdminResponse` (7 campos del spec), `ActualizarConsultorioRequest` (`plan?`, `estado?` con `EstadoAdministrable`, `@AssertTrue` de al menos uno) y `MetricasResponse` (D4). Verificación: compila; 400 cubiertos en 2.6.
- [x] 2.2 `MetricasPlataforma` (única clase con SQL de `admin/`, D1): conteo de consultorios por estado, turnos activos por mes de `inicio`, emails `ENVIADA` por mes de `enviada_at`, `FALLIDA` por mes de `programada_para`, enviados hoy y pendientes vencidos; Javadoc de excepción a la regla de consultas nativas y `shortcut:` cruzado con `ProcesadorNotificaciones.enviadosHoy`. Verificación: 2.8.
- [x] 2.3 `AdminConsultorioService` con `@PreAuthorize("hasRole('ADMIN_SAAS')")`: `listar()` ordenado por alta descendente; `actualizar(id, req)` con `findByIdForUpdate`, validación completa antes de modificar, no-op sin auditoría y `AuditService.registrar` dentro de `TenantContext.ejecutarCon(id, …)` por cada cambio efectivo (D2, D3); `metricas()` que completa 6 meses con 0 usando el `Clock`. Verificación: 2.6 y 2.7.
- [x] 2.4 `AdminController` (`/api/admin`, `@PreAuthorize` de clase) y `AdminExceptionHandler` (`assignableTypes`) con 404 y 409 como `ProblemDetail`. Verificación: 2.6.
- [x] 2.5 `AdminFronteraTest` (unitario, escaneo de `src/main/java/ar/turnos/admin/`): falla con `comoSistema(`, imports de `pacientes`, `clinica`, `listaespera` o `turnos` (salvo `TurnoEstado`), nombres de tablas prohibidas o columnas `destinatario`/`payload`, y SQL fuera de `MetricasPlataforma`. Verificación: pasa en `./gradlew test` local; se prueba a mano que falla agregando un `comoSistema(` temporal.
- [x] 2.6 `AdminApiIntegrationTest`: 401 sin sesión, 403 con `ODONTOLOGO` y `RECEPCION`, 403 sin CSRF, listado (varios estados y vacío), cambio de plan, suspender, reactivar, 400 (plan inválido, `PENDIENTE_VERIFICACION`, cuerpo vacío), 404, 409 (incluida la request combinada sin cambios parciales) y no-op. Verificación: CI `backend.yml` en verde.
- [x] 2.7 `AdminAuditoriaIntegrationTest`: fila por cambio con consultorio afectado, actor `USUARIO` del admin, IP y `{"anterior","nuevo"}`; dos filas en la request combinada; ninguna en 400/404/409 ni en no-op. Verificación: CI.
- [x] 2.8 `MetricasPlataformaIntegrationTest`: dos consultorios ficticios con turnos activos y cancelados, emails enviados y fallidos; meses vacíos en 0; borde de fin de mes y de día UTC con `Clock` fijo; cuota superada (150 %). Verificación: CI.
- [x] 2.9 `AdminSinDatosPacientesIntegrationTest` (RN-SG-03): paciente ficticio "Zoe Prueba-Admin", DNI 99000111, `zoe.paciente@ejemplo.test`, `+54 11 0000-0001`, con turno y `RESERVA_CONFIRMADA` encolada; las respuestas de listado, métricas y `PATCH` no contienen ninguno de esos valores; claves exactas del listado; admin → 403 en `/api/pacientes` y en la agenda. Verificación: CI.
- [x] 2.10 `SuspensionEfectoIntegrationTest`: tras suspender, `POST /api/public/c/{slug}/reservas` se rechaza; tras reactivar, una notificación `PENDIENTE` vencida de ese consultorio se envía (Mailpit o `EnviadorEmail` de prueba). Verificación: CI.

## 3. Mockup

- [x] 3.1 Revisar `mockups/admin.html` y `mockups/README.md` (incluidos en este change) contra la implementación prevista; generar capturas a 390 y 1440 en `mockups/previews/` como en C-07. Verificación: capturas presentes y README con la tabla de estados.

## 4. Página `/admin` (frontend `pages/admin/`)

- [x] 4.1 `pages/admin/admin.ts` con `rutasAdmin`: guard (sin sesión → `/login?volver=/admin`, otro rol → `/panel`), carga en paralelo de métricas y consultorios, estado de carga y error con "Probar de nuevo", usuario y "Cerrar sesión". Verificación: 4.4.
- [x] 4.2 Métricas (KPIs del mes actual, tabla de 6 meses, cuota "N de M (P %)", avisos al 80 % y 100 %) y tabla de consultorios con etiqueta de estado, fecha `es-AR` y estado vacío; `admin.css` solo con tokens. Verificación: 4.4 y comparación con el mockup.
- [x] 4.3 Acciones: `<select>` de plan con `PATCH`, control deshabilitado mientras espera y reversión ante error; "Suspender" con `<dialog>` de confirmación (Escape y "Cancelar" no envían y devuelven el foco), "Reactivar" directo; 409 muestra el mensaje sin cambiar la fila. Solo `textContent`/helpers de `dom.ts`, sin `any`. Verificación: 4.4.
- [x] 4.4 `admin.test.ts` (Vitest) con un escenario por cada escenario del spec `admin-page`. Verificación: `npm test` y `npm run build` (tsc estricto) en `frontend/`.

## 5. Integración con el panel (fuera de zona)

- [x] 5.1 `rutas.ts`: sumar `...rutasAdmin`. `shell.ts`: `ADMIN_SAAS` → `navegar('/admin', { reemplazar: true })`, quitar `sinConsultorio()`. `shell.test.ts`: reemplazar el test del aviso por los dos escenarios del spec `panel-shell` modificado. Verificación: `npm test` en `frontend/`.

## 6. Verificación final

- [x] 6.1 Local: `./gradlew test` en `backend/` (unitarios y `AdminFronteraTest`; los de Testcontainers se omiten sin Docker) y `npm test` + `npm run build` en `frontend/`. Verificación: salidas en el handoff.
- [ ] 6.2 Visual: `bootRun` contra PostgreSQL nativo + `vite dev`, login con el `ADMIN_SAAS` del seed local, recorrer `/admin` (cambiar plan, suspender, cancelar, reactivar) a 390 y 1440 y comparar con el mockup; capturas en `mockups/verify/`. Verificación: capturas y filas de auditoría consultadas en la base local.
- [x] 6.3 Handoff `knowledge-base/entrega/C-23.md`: qué se hizo, que los tests de integración no corrieron en local (solo CI), cambios fuera de zona y estado de las preguntas abiertas. Verificación: archivo presente.

## Workflow follow-up

- Al fusionar: marcar `[x]` C-23 en `CHANGES.md`, sincronizar specs y archivar el change.
- Si el product owner decide la pregunta abierta 2 (solo lectura de suspendidos), abrir un change transversal.

## Archivado con tareas pendientes (2026-11-29)

Se archivó con 19 de 21 tareas completas. Quedan pendientes, por decisión del equipo:

- **0.1**: no se registró la aprobación en el README del mockup como tarea; el equipo resolvió la pregunta abierta 1 (el mockup es referencia, se revisa en el PR y no bloquea) y esa decisión quedó escrita en `design.md` y en la línea `Approval` del README.
- **6.2**: verificación visual (`bootRun` contra PostgreSQL nativo + `vite dev`, login con el `ADMIN_SAAS` del seed, recorrer `/admin` a 390 y 1440, capturas en `mockups/verify/`, filas de auditoría en la base local) sin hacer: no había PostgreSQL local disponible. Hacerla antes de fusionar el PR.
