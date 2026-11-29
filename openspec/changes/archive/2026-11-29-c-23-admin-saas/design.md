# Design

## Context

Ver `proposal.md` (Why). Estado actual que condiciona el diseño:

- **Tenancy (C-04)**: el filtro `tenant` de Hibernate está habilitado en toda sesión y falla cerrado sin consultorio. `TenantContext.comoSistema(...)` abre la lectura de **todas** las entidades de negocio dentro del bloque. Hoy lo usan `CuentaPorEmail` (login), `ProcesadorNotificaciones` (outbox), `TokenService` y `ReservaPublicaController`. C-04 dejó para C-23 la pregunta de cómo leer agregados (design C-04, pregunta 5): "el modo sistema no impide por sí solo" leer pacientes.
- **`Consultorio` es la raíz del tenant**: no tiene filtro ni `consultorio_id`. Leerlo y modificarlo no necesita modo sistema. Hoy solo expone `activar()`.
- **SQL nativo no pasa por el filtro**: el `package-info` de `shared.tenancy` exige `consultorio_id = :consultorioId` en toda consulta nativa, salvo excepción explícita y revisada (precedente: `ProcesadorNotificaciones`).
- **Sesión del `ADMIN_SAAS`**: `TenantSesionFilter` no establece consultorio para él. Las APIs del consultorio ya lo rechazan con 403 por `@PreAuthorize("hasAnyRole('ODONTOLOGO','RECEPCION')")`.
- **Auditoría (C-04)**: `AuditService.registrar` toma el consultorio de `TenantContext.actual()` y el actor de `ActorSesionProvider` (usuario de la sesión).
- **Suspensión ya respetada**: `ReglasReserva` solo acepta reservas con estado `ACTIVO`, y la selección del outbox excluye consultorios `SUSPENDIDO` (sus notificaciones quedan `PENDIENTE`, default de C-05 pregunta 5).
- **Cuota**: `app.mail.daily-quota` (`APP_MAIL_DAILY_QUOTA`, 300 por defecto). `ProcesadorNotificaciones` cuenta los `ENVIADA` desde las 00:00 UTC en un método privado.
- **Frontend (C-07)**: `/panel/:seccion` con guard por sesión; el `ADMIN_SAAS` ve hoy `sinConsultorio()`. Estilos en `frontend/src/styles/components.css` con tokens.

## Goals / Non-Goals

**Goals:**
- Un único punto, fácil de encontrar y revisar, donde `admin/` lee datos de varios consultorios, y que por construcción solo devuelve números.
- Cero usos de `comoSistema(` en `admin/`.
- Tests que fallen si alguien agrega datos de pacientes a una respuesta de admin o una lectura de tablas de pacientes en `admin/`.

**Non-Goals:**
- Hacer cumplir el modo solo lectura del panel de un consultorio suspendido (pregunta abierta 2).
- Paginación, búsqueda o filtros del listado (con menos de 10 consultorios activos por cuota, KB 11).
- Gráficos: la página muestra números y una tabla.

## Decisions

### D1 — Lectura entre consultorios: una clase de agregados, sin modo sistema

- **Listado y cambios**: `ConsultorioRepository` (JPA). `Consultorio` no tiene filtro, así que no hace falta ningún modo especial. El servicio de admin solo devuelve DTOs con los 7 campos del spec.
- **Métricas**: `admin/MetricasPlataforma` (package-private, `@Repository`) es la **única** clase de `admin/` que consulta tablas de negocio de todos los consultorios. Reglas:
  - Solo SQL nativo de agregación (`count(*)` con `GROUP BY` por mes o estado). Ninguna consulta devuelve columnas de filas individuales.
  - Solo las tablas `consultorio`, `turno` y `notificacion`: de `turno` solo `inicio` y `estado`; de `notificacion` solo `estado`, `enviada_at` y `programada_para` (nunca `destinatario` ni `payload`, que tienen el email y los datos del paciente).
  - Nunca `paciente`, `odontograma_registro`, `evolucion_clinica`, `inscripcion_espera`, `oferta_*`, `token_*` ni `usuario`.
  - Javadoc que la declara excepción explícita a la regla de consultas nativas del `package-info` de `shared.tenancy`, igual que `ProcesadorNotificaciones`.
- **Autorización en dos capas**: `@PreAuthorize("hasRole('ADMIN_SAAS')")` a nivel de clase en el controller **y** en el servicio, para que un uso futuro del servicio desde otro controller no abra el acceso.
- **Guardas automáticas** (test unitario `AdminFronteraTest`, corre en local sin Docker): recorre los `.java` de `src/main/java/ar/turnos/admin/` y falla si encuentra `comoSistema(`, un `import ar.turnos.pacientes.`, `ar.turnos.clinica.`, `ar.turnos.listaespera.` o `ar.turnos.turnos.` (salvo `TurnoEstado`), o los nombres de tabla prohibidos en cualquier string. También falla si una clase distinta de `MetricasPlataforma` usa `createNativeQuery` o `JdbcTemplate`.
- **Por qué no `comoSistema`**: dentro del bloque cualquier repositorio JPA (incluido `PacienteRepository`) lee todos los consultorios. Una clase que solo agrega con SQL acota el riesgo a lo que esa clase escribe, y el test de frontera lo vigila.
- **Alternativa descartada**: vistas SQL o un rol de base de solo lectura con permisos por tabla. Más fuerte, pero necesita una migración y configuración de base que no tiene número reservado en `CHANGES.md` y no cambia el contrato.
- **Alternativa descartada**: recorrer consultorios con `ejecutarCon(id, ...)` y sumar. Correcto pero N consultas por métrica y no evita leer pacientes.

### D2 — Cambios de plan y estado

- Fuera de zona mínimo: `Consultorio.cambiarPlan(PlanConsultorio)`, `suspender()` y `reactivar()`. `suspender` exige `ACTIVO`; `reactivar` exige `SUSPENDIDO`; si no, lanzan una excepción que el handler de admin traduce a 409. Las transiciones viven en la entidad, como `Turno` y `TurnoEstado`.
- `AdminConsultorioService.actualizar(id, request)` en una transacción: `findByIdForUpdate(id)` (ya existe; serializa contra cambios concurrentes de C-08) → 404 si no existe → valida **todo** antes de modificar (con plan y estado juntos, una transición inválida rechaza la request entera) → aplica y audita cada cambio efectivo.
- Request: `{ "plan"?: "GRATUITO"|"PAGO", "estado"?: "ACTIVO"|"SUSPENDIDO" }`. Enum propio `EstadoAdministrable { ACTIVO, SUSPENDIDO }` para que Jackson rechace `PENDIENTE_VERIFICACION` con 400. Sin campos → 400 (`@AssertTrue`).
- Valor igual al actual: no-op, 200, sin auditoría (pregunta abierta 4).

### D3 — Auditoría con el consultorio afectado

- Cada cambio efectivo llama a `AuditService.registrar(accion, "consultorio", id, Map.of("anterior", x, "nuevo", y))` **dentro de** `TenantContext.ejecutarCon(consultorio.getId(), ...)`. Así la fila guarda el consultorio afectado (el `ADMIN_SAAS` no tiene contexto propio) y el odontólogo la verá en su auditoría (C-21). El actor sale de la sesión (`USUARIO`, id del admin).
- `ejecutarCon` envuelve **solo** la llamada a `registrar`: no habilita lecturas de negocio adicionales en admin.
- Acciones: `CONSULTORIO_PLAN_CAMBIADO`, `CONSULTORIO_SUSPENDIDO`, `CONSULTORIO_REACTIVADO`. Misma transacción: si algo falla después, no queda la fila (spec `audit-log`).

### D4 — Métricas

- Respuesta:
  ```json
  {
    "consultorios": { "activos": 0, "pendientesVerificacion": 0, "suspendidos": 0 },
    "meses": [ { "mes": "2026-11", "turnos": 0, "emailsEnviados": 0, "emailsFallidos": 0 } ],
    "cuotaHoy": { "enviados": 0, "cuotaDiaria": 300, "porcentaje": 0, "pendientesVencidos": 0 }
  }
  ```
- `meses`: 6 meses calendario en UTC, del más viejo al actual, completando con 0 los meses sin filas (se arma en Java a partir del `GROUP BY`).
- Turnos: `estado IN (RESERVADO, CONFIRMADO, ATENDIDO, AUSENTE)` (`TurnoEstado.ACTIVOS`) por mes de `inicio`. Así un turno reprogramado cuenta una vez y un cancelado no cuenta (pregunta abierta 5).
- Emails enviados: `estado = 'ENVIADA'` por mes de `enviada_at`. Fallidos: `estado = 'FALLIDA'` por mes de `programada_para`. V4 no tiene fecha de fallo ni `updated_at`; `Notificacion.registrarFallo` deja `programada_para` en el último intento programado, que corre a lo sumo un tick (5 min) después. Aproximación aceptada, sin migración.
- Cuota de hoy: misma definición que `ProcesadorNotificaciones.enviadosHoy` (ENVIADA desde las 00:00 UTC). Se replica la consulta en `MetricasPlataforma` en lugar de exponer el método privado de C-05 (fuera de zona). `porcentaje = enviados * 100 / cuota`, entero, sin tope. `pendientesVencidos`: `PENDIENTE` con `programada_para <= ahora`, como el aviso de cuota de C-05.
- `Clock` inyectado (ya existe el bean) para testear los bordes de mes y de día.

### D5 — API y errores

- `AdminController` en `/api/admin`: `GET /consultorios`, `PATCH /consultorios/{id}`, `GET /metricas`. DTOs `record` con Bean Validation; errores como `ProblemDetail` con un `@RestControllerAdvice(assignableTypes = AdminController.class)` para la excepción de transición (409) y `ConsultorioNoEncontrado` (404). Los 400 de validación y 401/403 los resuelven los handlers existentes.
- Cadena de seguridad: la de `/api/**` con sesión y CSRF (C-06). No se toca `SecurityConfig`.

### D6 — Página `/admin`

- `frontend/src/pages/admin/admin.ts` exporta `rutasAdmin: Route[]` con `/admin`. Reusa `consultarSesion`, `api`, `el`/`mount`, `alerta`/`mensajeDe` y las clases del shell de C-07 (barra superior, `main`), sin navegación lateral (una sola pantalla).
- Guard igual al del panel: consulta la sesión; sin sesión → `/login?volver=/admin`; rol distinto → `/panel`.
- Carga métricas y consultorios en paralelo. Plan: `<select>` por fila; estado: botón con confirmación en `<dialog>` nativo (foco atrapado, Escape cierra, el foco vuelve al botón). Fechas y horas con `Intl.DateTimeFormat('es-AR', { timeZone: 'America/Argentina/Buenos_Aires' })`, nunca en UTC: el aviso de cuota agotada calcula el próximo 00:00 UTC (reinicio de la cuota) y lo muestra en hora de Buenos Aires ("salen mañana desde las 21:00"). La API sigue devolviendo instantes UTC y los meses de las métricas siguen siendo meses UTC (D4, pregunta 5).
- Estilos: `components.css` ya tiene `shell`, `alert`, `btn`, `empty-state` y `page-head`. Tabla (`table-wrap`), `kpi` y `chip` (etiqueta de estado) existen solo en `design-system/components.html`: se copian a `pages/admin/admin.css`, solo con tokens (sin tocar `components.css`, que es fuera de zona).
- Mockup: `mockups/admin.html` con el formato de C-07 (ver pregunta abierta 1).

### D7 — `ADMIN_SAAS` en `/panel`

- Fuera de zona: en `shell.ts`, la rama `usuario.rol === 'ADMIN_SAAS'` pasa de `montar(sinConsultorio())` a `navegar('/admin', { reemplazar: true })`; `sinConsultorio()` y su texto se eliminan. Se actualiza el test de `shell.test.ts` que hoy espera el aviso. `rutas.ts` suma `...rutasAdmin`. El login ya navega a `/panel`, que redirige; no se toca `login.ts`.

### D8 — Tests

| Test | Dónde corre | Cubre |
|---|---|---|
| `AdminFronteraTest` (escaneo de fuentes) | local y CI | D1: sin `comoSistema`, sin imports ni tablas de pacientes, SQL solo en `MetricasPlataforma` |
| `AdminApiIntegrationTest` | CI (Testcontainers) | 401/403/CSRF, listado, plan, suspensión, reactivación, 400/404/409, no-op |
| `AdminAuditoriaIntegrationTest` | CI | filas de auditoría por cambio, dos filas por request combinada, sin fila en errores |
| `AdminSinDatosPacientesIntegrationTest` | CI | RN-SG-03: paciente ficticio "Zoe Prueba-Admin" cargado con turno y email encolado; ninguna respuesta de admin contiene sus datos; claves exactas del listado; admin → 403 en `/api/pacientes` y agenda |
| `MetricasPlataformaIntegrationTest` | CI | conteos por mes con 2 consultorios, meses vacíos, borde de mes UTC, cuota > 100 % |
| `SuspensionEfectoIntegrationTest` | CI | reserva rechazada tras suspender; outbox envía tras reactivar |
| `admin.test.ts` (Vitest) | local y CI | guard, métricas y avisos de cuota, tabla y vacío, plan, suspender con confirmación y cancelar, 409, error de carga |
| `shell.test.ts` (ajuste) | local y CI | `ADMIN_SAAS` → `/admin` |

Todos con datos ficticios (`@ejemplo.test`, DNI 99xxxxxx, teléfonos `0000`).

## Cambios fuera de zona

| Archivo | Cambio | Motivo |
|---|---|---|
| `backend/.../consultorio/Consultorio.java` | `cambiarPlan`, `suspender`, `reactivar` (+ excepción de transición) | La entidad es de C-08/C-06; las transiciones van en la entidad (D2) |
| `frontend/src/rutas.ts` | `...rutasAdmin` | Registrar `/admin` |
| `frontend/src/pages/panel/shell.ts` y `shell.test.ts` | Redirigir `ADMIN_SAAS` a `/admin`, quitar `sinConsultorio()` | D7, spec `panel-shell` modificado |

Se piden en el mismo PR con revisión del responsable de cada zona (CODEOWNERS si aplica).

## Requisitos sin respaldo directo en la ficha

Ninguno agrega reglas de negocio; son decisiones de interfaz o defaults, cada uno con su pregunta abierta:

- Transiciones permitidas (solo `ACTIVO` ↔ `SUSPENDIDO`; `PENDIENTE_VERIFICACION` no se suspende ni se activa por admin).
- No-op sin auditoría.
- Ventana de 6 meses, meses en UTC y definición de "turnos por mes".
- Avisos de cuota en la página al 80 % y 100 % (los umbrales salen de KB 11, el aviso en pantalla no).
- Redirección del `ADMIN_SAAS` de `/panel` a `/admin` (cambia un requisito de C-07).
- Auditoría ligada al consultorio afectado (visible para el odontólogo en C-21).
- Test de frontera de código fuente (pedido del usuario, no de la ficha).

## Risks / Trade-offs

- [El test de frontera es por texto y se puede esquivar] → complementa, no reemplaza, la revisión del PR (governance ALTO) y los tests de integración con datos de pacientes.
- [La consulta de cuota se duplica con C-05 y puede divergir] → comentario `shortcut:` en ambas apuntando a la otra; si cambia la definición, extraer un método compartido en `notificaciones/`.
- [Meses en UTC difieren del mes local del consultorio en las últimas 3 h del mes] → aceptable para métricas de plataforma; pregunta abierta 5.
- [Suspender no cierra sesiones ni limita el panel] → la ficha no lo pide; los efectos de RN-MT-03 que sí existen (reservas y emails) quedan verificados por test. Pregunta abierta 2.
- [Las notificaciones de un consultorio suspendido se acumulan y al reactivar salen todas, incluso recordatorios viejos] → el outbox ya re-verifica el estado del turno antes de enviar recordatorios y ofertas (KB 11); la cuota diaria limita la ráfaga.

## Migration Plan

Sin migraciones ni variables de entorno nuevas. Despliegue normal; rollback revirtiendo el PR (no hay cambios de datos salvo plan/estado que el admin haya modificado, auditados).

## Open Questions

Cada una tiene un default ya reflejado en specs y tareas; cambiarla toca solo escenarios puntuales.

1. ~~¿Aplica la política de mockups a la página de admin?~~ **Resuelta (2026-11-29, equipo)**: `/admin` es una página interna; `mockups/admin.html` queda como referencia, se revisa en el PR y **no bloquea** la implementación.
2. **Modo solo lectura y exportación para usuarios de un consultorio suspendido (RN-MT-03, RN-SG-04).** *Default*: fuera de C-23 (la ficha no lo incluye y C-08 lo dejó "para C-23 o un change transversal"); el panel sigue funcionando igual. Decide: product owner; si entra, es un change transversal que toca todas las APIs de escritura.
3. **Notificaciones de un consultorio suspendido** (C-05 pregunta 5). *Default*: siguen `PENDIENTE` y salen al reactivar. Alternativa: marcarlas `FALLIDA` al suspender. Decide: product owner.
4. **Valor igual al actual.** *Default*: 200 sin cambio ni auditoría. Alternativa: auditar también el intento. Decide: equipo.
5. **Definición de "turnos por mes"** (US-081 no la precisa). *Default*: turnos activos (no cancelados ni reprogramados) por mes de inicio en UTC, últimos 6 meses. Decide: product owner.
6. **Suspender un consultorio `PENDIENTE_VERIFICACION`.** *Default*: 409 (solo `ACTIVO` se suspende; activar sin verificar saltearía RN-AU-02). Decide: product owner.
7. **Aviso de cuota agotada al `ADMIN_SAAS`** (C-05 pregunta 4: "el aviso en el panel queda para C-23"). *Default*: aviso en la página `/admin`; el log diario de C-05 sigue. Sin email (no saldría con la cuota agotada).
