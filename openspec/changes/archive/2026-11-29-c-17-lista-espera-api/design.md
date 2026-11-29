# Design

## Context

Lo que ya existe y condiciona el diseño (leído en el código de `backend/`):

- `TurnoService` (C-10/C-12) es el único punto que crea turnos. `crear(pacienteId, prestacionId, inicio, origen, esSobreturno)` llama al método privado `insertar`, que toma `SELECT … FOR UPDATE` sobre el sillón antes del insert y traduce la violación de `turno_sin_solapamiento` a `HorarioOcupadoException`; después audita `TURNO_CREADO`, emite el token de gestión y encola `RESERVA_CONFIRMADA`. Siempre crea el turno en `RESERVADO`. `confirmar` es idempotente y audita `TURNO_CONFIRMADO`. `insertar` no es público: el camino que respeta el lock y la exclusión es `crear`.
- `TurnoLiberado(consultorioId, turnoId, sillonId, pacienteId, prestacionId, inicio, fin, esSobreturno, motivo)` se publica dentro de la transacción en `cancelar` y `reprogramar`. `turnos` no conoce a `listaespera`.
- Un `HorarioOcupadoException` deja la transacción marcada para rollback: cualquier escritura posterior va en una transacción nueva (C-14 calcula alternativas así).
- `ReservaPublicaService` (C-14) resuelve el slug con `TenantContext.comoSistema` y corre el resto en `ejecutarCon`. La regla RN-RE-04 vive en su método privado `pacienteDeLaReserva`, que lanza `ReservaRechazadaException` (422 `/problems/contactar-consultorio`, 409 `/problems/reservas-no-disponibles`).
- `NotificacionService.encolar(tipo, destinatario, payload, programadaPara)` exige transacción (`MANDATORY`) y plantillas HTML y texto existentes. `OFERTA_HUECO` (prioridad 1), `INSCRIPCION_ESPERA` (4) y `OFERTA_TOMADA` (4) ya están en el enum y en `notificacion_tipo_check`, sin plantillas. `notificacion` no tiene `oferta_envio_id` (el handoff de C-05 deja a C-17 sumarla).
- `BaseTenantEntity` asigna y valida `consultorio_id`; el filtro `tenant` admite modo sistema. `AbstractTenantIsolationTest` da `consultorioA()`, `consultorioB()` y `comoConsultorio`.
- `TareaPeriodica` + `TickRunner`: tareas idempotentes que corren cada 5 minutos o desde el tick externo.
- `SecurityConfig` tiene `/api/public/**` sin sesión ni CSRF, y un límite de tasa sobre `GET /api/public/**`.
- `Consultorio` tiene `anticipacionMinimaReservaMin` (60), `horizonteReservaDias` (60) y `zonaHoraria`.
- Hash de tokens: `TokenCuentaService.hash` (SHA-256), reusado por `TokenService`.

## Goals / Non-Goals

**Goals:**
- Reocupar cada horario liberado con el primer inscripto que acepte, sin doble turno bajo concurrencia.
- Reusar `TurnoService`, `NotificacionService`, `AuditService`, `TenantContext`, el hash de tokens y la regla RN-RE-04 de C-14, sin duplicarlos.
- Contratos estables para C-18 y datos suficientes para C-21.

**Non-Goals:**
- Pantallas (C-18) y reportes (C-21).
- Email `OFERTA_TOMADA` (ver Preguntas abiertas, P1).
- Re-verificar el estado de la oferta en `ProcesadorNotificaciones` antes de enviar (KB 11; zona de C-05, P8).
- Cambiar `TurnoService` o el evento `TurnoLiberado`.

## Decisions

### D1. Módulo y entidades
Todo en `ar.turnos.listaespera`: `InscripcionEspera`, `OfertaHueco` y `OfertaEnvio` extienden `BaseTenantEntity`; ids UUID; relaciones como ids (como `Turno`). `OfertaHueco` lleva `@Version`. Enums `EstadoInscripcion` (`ACTIVA`, `ASIGNADA`, `CANCELADA`, `VENCIDA`) y `EstadoOferta` (`ABIERTA`, `TOMADA`, `EXPIRADA`, `ANULADA`), con las transiciones como métodos de la entidad (`tomar(turnoId)`, `anular()`, `expirar()`, `asignar()`, `cancelar()`), al estilo de `Turno`.

### D2. Migración `V8__lista_espera.sql`
- `inscripcion_espera`: `id`, `consultorio_id`, `paciente_id` FK, `prestacion_id` FK NULL, `fecha_desde`, `fecha_hasta` (`CHECK fecha_hasta >= fecha_desde`), `estado` (CHECK), `token_baja_hash char(64) NOT NULL UNIQUE`, `created_at`, `updated_at`. Índice único parcial `inscripcion_espera_activa_idx (consultorio_id, paciente_id) WHERE estado = 'ACTIVA'`. Índice `(consultorio_id, estado, created_at)` para la búsqueda de compatibles.
- `oferta_hueco`: `id`, `consultorio_id`, `sillon_id`, `turno_liberado_id` FK `UNIQUE`, `prestacion_id`, `inicio`, `fin` (`CHECK fin > inicio`), `estado`, `turno_asignado_id` FK NULL, `expira_at`, `version`, `created_at`, `updated_at`; `CHECK ((estado = 'TOMADA') = (turno_asignado_id IS NOT NULL))`. Índice `(estado, expira_at)` para el tick y `(consultorio_id, inicio)` para el panel.
- `oferta_envio`: `id`, `consultorio_id` (corrección a KB 04, para `BaseTenantEntity`), `oferta_id` FK, `inscripcion_id` FK, `token_hash char(64) NOT NULL UNIQUE`, `enviado_at`, `aceptado_at` NULL, `created_at`; `UNIQUE (oferta_id, inscripcion_id)`.
- `ALTER TABLE notificacion ADD COLUMN oferta_envio_id uuid REFERENCES oferta_envio (id)` (KB 04 y handoff de C-05). No se edita ninguna migración existente.

### D3. Inscripción pública
`ListaEsperaPublicaController` en `POST /api/public/c/{slug}/lista-espera`. Resuelve el slug como C-14 y sigue en `ejecutarCon`. Validación con Bean Validation más reglas puras en `ReglasListaEspera` (rango, horizonte, hoy en la zona del consultorio), probables sin Docker. No se valida el estado ni el plan del consultorio (P5).
Para RN-RE-04 se cambia `pacienteDeLaReserva` de C-14 a un método público `resolverPaciente(Consultorio, dni, nombre, apellido, email, telefono)` sin cambiar su comportamiento; la reserva y la inscripción lo llaman (cambio fuera de zona aprobado, ver "Cambios fuera de zona"). Se descartó copiar la regla (dos fuentes de verdad) y moverla a `PacienteService` (arrastra `ReservaRechazadaException` y el contacto del consultorio a `pacientes`).
Antes de insertar se busca la inscripción activa del paciente (409 `/problems/inscripcion-activa`); la carrera la cierra el índice único parcial, cuya violación se traduce al mismo 409 con `Restricciones.viola`. Token de baja: 32 bytes de `SecureRandom` en Base64 URL, solo el hash en la base, el claro solo en el payload del email.

### D4. Baja por token
`POST /api/public/lista-espera/baja/{token}`. El hash se busca primero en `inscripcion_espera.token_baja_hash` y, si no está, en `oferta_envio.token_hash` (para llegar a su inscripción), con `TenantContext.comoSistema` solo para esa búsqueda y luego `ejecutarCon`. Así cada email de oferta lleva su link de baja sin guardar el token de baja en claro ni rotarlo (rotarlo rompería el link del email de inscripción). Respuesta 204 en todos los estados de una inscripción encontrada; solo `ACTIVA` cambia y audita. Link del email: `{app.base-url}/lista-espera/baja/{token}` (ruta de frontend pendiente de C-18, P6).

### D5. Listener de `TurnoLiberado`
`OfertaListener` con `@TransactionalEventListener(phase = AFTER_COMMIT)` y `@Transactional(propagation = REQUIRES_NEW)`, todo dentro de `TenantContext.ejecutarCon(evento.consultorioId(), …)`. Pasos:
1. Si `esSobreturno` (P2) o `inicio <= ahora + anticipacion`, termina.
2. Si ya hay oferta para `turnoId`, termina (idempotencia); la UNIQUE de `turno_liberado_id` es la garantía si dos procesos compiten, y su violación se ignora con un log de ids.
3. Crea la oferta (`expira_at = inicio − anticipacion`) y audita `OFERTA_CREADA`.
4. Busca compatibles con una consulta JPQL: `ACTIVA`, `fecha_desde <= díaLocal <= fecha_hasta`, `paciente_id <> liberador`, y duración de `coalesce(inscripción.prestacion, liberada)` `<=` duración del horario, con prestación activa y reservable online si la inscripción tiene una; orden `created_at`, `setMaxResults(20)`.
5. Por cada una: envío con token nuevo, `OFERTA_HUECO` con `nombre`, `prestacion` (la que se asignaría), `fecha`, `hora`, `link` `/o/{token}`, `linkBaja` y `direccion`, y vínculo `oferta_envio_id` en la notificación.
6. Sin compatibles: `expirar()` en la misma transacción.
Un fallo se loguea con ids y no afecta la cancelación ya confirmada (Risks).

### D6. Aceptación
`OfertaPublicaService.aceptar(token)`:
1. Resuelve el envío por hash con `comoSistema` (404 si no existe) y sigue en `ejecutarCon`.
2. Valida: oferta `TOMADA` o `ANULADA` → 409 `oferta-tomada` (también si el mismo destinatario repite la aceptación, P13); `EXPIRADA` o `expira_at <= ahora` → 410 `oferta-expirada` (el tick corre cada 5 minutos, así que el vencimiento se mira acá); inscripción no `ACTIVA` → 410 (P3).
3. `turnoService.crear(pacienteId, prestacionId, inicio, LISTA_ESPERA, false)` y `turnoService.confirmar(id)` en la misma transacción (**aprobado el 2026-11-29**). Esto hereda el lock del sillón, la exclusión, el token de gestión, `RESERVA_CONFIRMADA` y la auditoría de turno sin tocar `TurnoService`. Costo: el turno pasa por `RESERVADO` dentro de la misma transacción y quedan dos filas de auditoría (`TURNO_CREADO` y `TURNO_CONFIRMADO`); nadie ve el estado intermedio. Se descartó sumar a `TurnoService` un parámetro de estado inicial: cambia el contrato de C-10/C-12 para un solo llamador.
4. `oferta.tomar(turnoId)`, `envio.aceptar(ahora)`, `inscripcion.asignar()`, `flush` y auditoría `OFERTA_TOMADA`.
5. Errores: `ObjectOptimisticLockingFailureException` → 409 `oferta-tomada`. `HorarioOcupadoException` → el controller abre una transacción nueva (`TransactionTemplate`, como las alternativas de C-14), relee la oferta y solo si sigue `ABIERTA` la pasa a `ANULADA` y audita `OFERTA_ANULADA`; responde 409 `oferta-tomada`. Si la releyó `TOMADA`, perdió contra otra aceptación y no se anula.
Con dos aceptaciones simultáneas, el lock del sillón serializa los inserts: la segunda espera, inserta, choca con la exclusión, relee la oferta `TOMADA` y responde 409.

### D7. Consulta pública de la oferta
`GET /api/public/ofertas/{token}` → `{estado, inicio, fin, prestacion, consultorio: {nombre, direccion, telefono, emailContacto}}`, con `OffsetDateTime` en la zona del consultorio (como C-14). `estado` es el guardado: hasta el próximo tick, una oferta vencida puede verse `ABIERTA` y responder 410 al aceptar (P14). `fin` es el que tendría el turno (inicio + duración de la prestación que se asignaría).

### D8. Tareas periódicas
`ExpirarOfertasTarea` y `VencerInscripcionesTarea` implementan `TareaPeriodica`. Corren con `comoSistema` y cargan las filas afectadas por entidad (no un UPDATE masivo) para respetar `@Version` y `@PreUpdate`: `ABIERTA` con `expira_at <= ahora` → `expirar()`; `ACTIVA` con `fecha_hasta < (now() at time zone consultorio.zona_horaria)::date` → `vencer()`, con la fecha calculada en la consulta por join con `consultorio`. Un conflicto de versión en una oferta (la tomaron en paralelo) se ignora: queda para el estado que ganó. Sin auditoría por fila (P4).

### D9. Panel
`ListaEsperaController`: `GET /api/lista-espera` → `{inscripciones: [{id, pacienteId, nombre, apellido, prestacion, fechaDesde, fechaHasta, creadaAt}], ofertas: [{id, inicio, fin, prestacion, estado, envios, turnoAsignadoId}]}`; `DELETE /api/lista-espera/{id}` → 204/404/409. Roles `ODONTOLOGO` y `RECEPCION` (KB 03: R D). Las ofertas `ABIERTA` del listado le sirven a C-18 para marcar `evento--oferta` en la agenda sin otro endpoint. Las ofertas se listan desde el inicio del día local de hoy (P7).

### D10. Errores
`ListaEsperaExceptionHandler` (`@RestControllerAdvice` del paquete) con `ProblemDetail`: `/problems/inscripcion-activa` (409), `/problems/oferta-tomada` (409), `/problems/oferta-expirada` (410), 404 `about:blank` para token o id inexistente. 400 de validación de campos reusa `ApiExceptionHandler`; el 422 de RN-RE-04 (`ReservaRechazadaException`, hecha pública) y el 400 por DNI inválido los mapea este mismo handler, porque `ReservaPublicaExceptionHandler` solo atiende a su controller.

### D11. Límite de tasa
**P9 resuelta (equipo, 2026-11-29):** la inscripción pública lleva límite de tasa por IP (RN-SG-05, KB 03) reutilizando el `LimiteTasaFilter` de C-06, sin modificarlo. `SecurityConfig.publicSecurity` suma una instancia con matcher `POST /api/public/c/*/lista-espera` y su propio cupo `app.public.limite-tasa.inscripciones` (10 por hora, configurable en `application.yml`; cupo separado del de reservas, P12). `GET /api/public/ofertas/*` sigue cubierto por el límite de consultas de C-14. `aceptar` y `baja` quedan sin límite propio: se aceptan solo con token de 128 bits.

### D12. Emails
Plantillas `oferta_hueco.{html,txt}` e `inscripcion_espera.{html,txt}` con `_layout.html`, sin datos clínicos ni DNI. El `PlantillasEmailTest` parametrizado de C-12 suma los dos tipos.

## Risks / Trade-offs

- **Fallo del listener después del commit** → la cancelación queda hecha sin oferta y el horario vuelve solo a la reserva online. Mitigación: log de error con ids y test de que un fallo no revierte la cancelación. No hay reintento automático (P10).
- **Oferta enviada pero horario ya reservado online** → el paciente ve 409 al aceptar y la oferta queda `ANULADA` (SU-05 aceptado). Las ofertas ya encoladas igual se envían mientras C-05 no re-verifique (P8).
- **Paso por `RESERVADO` dentro de la aceptación** → doble auditoría de turno; aceptable y visible solo en `auditoria`.
- **Tick con muchas filas** → se cargan entidades una por una; con el volumen esperado (< 10 consultorios, KB 11) alcanza. `shortcut: carga por entidad, pasar a UPDATE por lotes con control de versión si el tick supera algunos segundos`.
- **Tests de integración solo en CI** (sin Docker en local): concurrencia, listener y exclusión se validan en `backend.yml`.

## Preguntas abiertas

Cada una tiene un valor por defecto que se implementa si nadie responde antes.

| # | Pregunta | Por defecto | Fuente |
|---|---|---|---|
| P1 | ¿Se envía `OFERTA_TOMADA` a los demás destinatarios cuando alguien acepta? El enum lo tiene, pero KB 11 no le da disparador y DD-08 acepta que los demás vean "ya fue tomado" al abrir el link. | No se envía; sin plantilla. | KB 11, DD-08 |
| P2 | ¿Un sobreturno cancelado genera oferta? No libera disponibilidad (la exclusión no lo cuenta) y la KB no lo menciona. | No genera oferta. | RN-TU-06, KB 04 |
| P3 | ¿Puede aceptar una oferta quien ya tiene la inscripción `ASIGNADA` por otra oferta? | No: inscripción no `ACTIVA` → 410. | RN-LE-04, Flujo 4 (casos de error) |
| P4 | ¿Se auditan las expiraciones y vencimientos del tick? RN-SG-02 no nombra la lista de espera. | No (cambios por tiempo, sin actor). Se auditan inscripción, baja, oferta creada, tomada y anulada. | RN-SG-02 |
| P5 | ¿La inscripción se rechaza si el consultorio no está `ACTIVO` (suspendido o sin verificar), como la reserva de C-14? ¿Respeta el límite mensual del plan gratuito? | No se valida ni el estado ni el plan en C-17. | Sacado de specs (estaba por coherencia con C-14); RN-PL-01, PA-01 |
| P6 | Ruta de frontend de la baja: no está en KB 03. | `/lista-espera/baja/{token}`; C-18 la confirma. | KB 03 |
| P7 | ¿Qué ofertas muestra el panel? | Las de inicio desde hoy (zona del consultorio), todas los estados. | US-053 |
| P8 | ¿El procesador del outbox debe descartar una `OFERTA_HUECO` cuya oferta ya no está `ABIERTA`? KB 11 lo pide, pero toca C-05. | Fuera de C-17; se deja `oferta_envio_id` en la notificación para hacerlo después. | KB 11 |
| P9 | ¿Las inscripciones públicas necesitan límite de tasa por IP (RN-SG-05: 10/h)? ¿Y `aceptar` y `baja`? | **Resuelta (2026-11-29):** sí, solo la inscripción, con el limitador de C-06 y cupo propio configurable (D11). `aceptar` y `baja` no. | RN-SG-05, KB 03 |
| P10 | ¿Reintentar la creación de ofertas si el listener falla? | No en v1; se loguea. | — |
| P11 | IN-01: token por destinatario vs. uno por turno. | Uno por destinatario (SU-04, como modela la KB). | IN-01 |
| P12 | Si se agrega el límite de P9: ¿cupo compartido con las reservas o uno por endpoint? | Cupo propio de inscripciones (`app.public.limite-tasa.inscripciones`), por IP. | RN-SG-05 |
| P13 | ¿Aceptar dos veces con el mismo token debe devolver 200 con el mismo turno (idempotencia, RN-EX-01)? | No: la segunda aceptación ve la oferta `TOMADA` y responde 409 `oferta-tomada`. | Sacado de specs (RN-EX-01, no la ficha) |
| P14 | ¿El GET de la oferta debe informar `EXPIRADA` una oferta `ABIERTA` ya vencida, antes de que corra el tick? | No: muestra el estado guardado; aceptar igual responde 410. | Sacado de specs (sin fuente en la KB) |

## Requisitos sin respaldo explícito en la ficha C-17

Criterio: se queda solo lo que hace falta para cumplir la ficha o un compromiso de otro change. Lo demás salió de specs y tasks y pasó a Preguntas abiertas.

| Requisito | Decisión | Motivo |
|---|---|---|
| Baja con el token de una oferta (D4) | Se queda | La ficha pide baja por token según RN-LE-08, que exige un link de baja en cada email de oferta; con tokens solo como hash (RN-SG-01) no hay otra forma sin rotar el token de baja |
| `consultorio_id` en `oferta_envio` (D2) | Se queda | Las entidades nuevas extienden `BaseTenantEntity` (RN-MT-01, regla dura); corrección a KB 04 |
| `notificacion.oferta_envio_id` (D2) | Se queda | Compromiso del handoff de C-05: C-17 suma la columna con `ALTER TABLE` |
| Plantillas `oferta_hueco` e `inscripcion_espera` (D12) | Se queda | Sin ellas `NotificacionService` rechaza los emails que la ficha exige (envíos de oferta, link de baja de RN-LE-08) |
| RN-RE-04 en la inscripción y método público de `ReservaPublicaService` (D3) | Se queda | La inscripción necesita resolver el paciente por DNI (RN-LE-01); aprobado el 2026-11-29 |
| Límite de tasa de inscripciones | Se queda (P9 resuelta, 2026-11-29) | Decisión del equipo: RN-SG-05 y KB 03 |
| Aceptación idempotente con el mismo token | Sale → P13 | RN-EX-01 no está entre las reglas de la ficha |
| Estado efectivo `EXPIRADA` en el GET antes del tick | Sale → P14 | Sin fuente; el 410 al aceptar ya cubre "410 si expiró" |
| Estado del consultorio en la inscripción | Sale → P5 | Solo por coherencia con C-14 |

## Cambios fuera de zona

| Archivo | Change dueño | Cambio | Estado |
|---|---|---|---|
| `turnos/publico/ReservaPublicaService.java` | C-14 | `pacienteDeLaReserva` privado pasa a `resolverPaciente` público, sin cambio de comportamiento (D3) | Aprobado el 2026-11-29 |
| `turnos/publico/ReservaPublicaService.java` (clase) | C-14 | La clase pasa de package-private a `public`, para que `listaespera` llame a `resolverPaciente`. Solo visibilidad | Aprobado el 2026-11-29 |
| `turnos/publico/ReservaRechazadaException.java` | C-14 | La clase y sus accesores `status()`, `tipo()` y `propiedades()` pasan a `public`, porque `ReservaPublicaExceptionHandler` solo atiende a `ReservaPublicaController` y `ListaEsperaExceptionHandler` mapea el 422 de RN-RE-04. Solo visibilidad | Aprobado el 2026-11-29 |
| `src/test/resources/templates/email/inscripcion_espera.{html,txt}` | C-05 | Se borra el fixture de test: era una plantilla provisoria que tapaba a la real `main/resources/templates/email/inscripcion_espera.*` (D12) | Aprobado el 2026-11-29 |
| `notificaciones/Notificacion.java` | C-05 | Permite vincular `ofertaEnvioId` (D2) | Compromiso del handoff de C-05 |
| `shared/security/SecurityConfig.java`, `application.yml` | C-06 / C-14 | Una instancia más de `LimiteTasaFilter` y el cupo `inscripciones` (D11) | Aprobado el 2026-11-29 (P9) |
