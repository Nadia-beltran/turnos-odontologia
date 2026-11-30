# Design

## Context

Motivación y alcance: ver `proposal.md`. Requisitos: ver `specs/`.

Estado actual relevante (observado en el código):

- `TurnoService` ya hace las transiciones (`confirmar` idempotente; `cancelar` y `reprogramar` atómicos), audita, publica `TurnoLiberado` y encola `RESERVA_CONFIRMADA`, `TURNO_CANCELADO` y `TURNO_REPROGRAMADO`. No encola `RECORDATORIO`.
- El link con el token en claro solo existe en el momento de emitir el token, y se guarda únicamente en el `payload` del outbox.
- `TokenService.resolver(token)` busca el hash en modo sistema y devuelve `turnoId` y `consultorioId`, o lanza `TokenGestionInvalidoException` con su `Motivo` (`INEXISTENTE`, `REVOCADO`, `VENCIDO`). Hoy esa excepción no lleva el consultorio. El token vence en el inicio del turno.
- La tabla `notificacion` (V4) no tiene vínculo con el turno. Sus estados son `PENDIENTE`, `ENVIADA` y `FALLIDA`, con un CHECK sin nombre explícito (PostgreSQL lo llama `notificacion_estado_check`).
- `ProcesadorNotificaciones` corre en modo sistema con `FOR UPDATE OF n SKIP LOCKED` y cuenta en la cuota solo las `ENVIADA`.
- Ya existen `turno.recordatorio_enviado_at` (V7) y `consultorio.horas_recordatorio` (V6, entre 25 y 168 y 48 por defecto).
- `/api/public/**` ya es público y tiene el límite de tasa con Bucket4j (C-14). `ReservaPublicaController` muestra el patrón: resolver el tenant y después correr dentro de `TenantContext.ejecutarCon`.
- `CHANGES.md` no reserva ningún número de migración para C-15. La última existente es `V9__clinica.sql`.

## Goals / Non-Goals

**Goals:**
- Un único punto de entrada por token (`turnos.gestion`) que reutilice `TurnoService` y no duplique reglas de estado.
- La regla de 24 h como función pura, con `Clock` inyectado, para que el borde y la zona horaria se puedan testear sin base.
- Recordatorios correctos ante cancelación o reprogramación por cualquier actor: panel, paciente o bloqueo.

**Non-Goals:**
- Pantallas (`/t/{token}` es C-16).
- Reprogramar recordatorios ya encolados cuando el consultorio cambia `horas_recordatorio`.
- Descarte de `OFERTA_HUECO` (C-17 dejó `oferta_envio_id` para eso). La migración no lo impide, pero C-15 no lo implementa.
- Proveedor de email (PA-03).

## Decisions

### D1. Paquete `ar.turnos.turnos.gestion`
`GestionTurnoController` (`/api/public/turnos/{token}`), `GestionTurnoService`, los DTOs `GestionTurnoResponse`, `AccionesPermitidas`, `ReprogramarTokenRequest` y `ReprogramacionResponse`, y `GestionTurnoExceptionHandler` (`@RestControllerAdvice(assignableTypes = GestionTurnoController.class)` con `@Order(HIGHEST_PRECEDENCE)`, igual que C-14).
- El controller resuelve el token con `TokenService.resolver` y ejecuta todo dentro de `TenantContext.ejecutarCon(consultorioId, …)`. Ningún dato del cliente elige el tenant (RN-MT-02).
- *Alternativa descartada*: sumarlo a `turnos.publico`. Ese paquete se resuelve por slug y tiene otro handler y otro contrato.

### D2. Rechazo de token con consultorio
`TokenGestionInvalidoException` suma un `consultorioId` nullable: con valor si el motivo es `REVOCADO` o `VENCIDO`, y `null` si es `INEXISTENTE`. `TokenService.resolver` ya tiene la fila de `token_gestion` (con `consultorio_id`) cuando detecta esos dos casos.
- El handler responde 404 de tipo `/problems/link-no-valido` con `motivo` y, si hay consultorio, `contacto { telefono, email }`. El consultorio se lee dentro de `ejecutarCon` de ese consultorio.
- Se eligió 404 para los tres motivos (en vez de 410 para revocado o vencido) para que el frontend maneje un solo caso de "link no válido". `motivo` alcanza para distinguirlos. Con 256 bits de token, la diferencia entre "no existe" y "revocado" no filtra nada útil.

### D3. Ventana de 24 h como función pura
`VentanaGestion.permiteModificar(Instant inicio, Instant ahora)` devuelve `ahora.isBefore(inicio.minus(24h))`. La comparación es en `Instant` (UTC), así que la zona horaria solo afecta cómo se muestra el límite (`limiteCancelacion = inicio − 24h`, en la zona del consultorio).
- Exactamente 24 h antes, la acción ya **no** se permite (Flujo 3: "solo si faltan más de 24 h").
- Las `acciones` del GET se calculan con la misma función y con el estado:
  - confirmar: el estado es `RESERVADO` o `CONFIRMADO`.
  - cancelar y reprogramar: el estado es `RESERVADO` o `CONFIRMADO` y además `permiteModificar`.
- Fuera de plazo se lanza `FueraDePlazoException`, que responde 409 de tipo `/problems/fuera-de-plazo` con el contacto.

### D4. Orden de los chequeos e idempotencia
Para cancelar, el orden es:
1. Resolver el token.
2. Si el turno ya está `CANCELADO`, devolverlo tal cual con 200 (RN-EX-01). Este chequeo va antes del de plazo, para que un reintento después del límite no responda 409.
3. Verificar el plazo.
4. Llamar a `TurnoService.cancelar(id, PACIENTE)`.

Para confirmar, se delega en `TurnoService.confirmar`, que ya es idempotente. Si el turno está `CANCELADO`, salta `TransicionInvalidaException` y responde 409.

Para reprogramar no hay idempotencia por token: el token original queda revocado y un reintento recibe 404 `REVOCADO` (está en la spec). El token nuevo **no** se devuelve, por RN-SG-01: viaja solo en el email.

Si dos solicitudes sobre el mismo turno llegan a la vez, `@Version` de `Turno` hace que una gane y la otra reciba 409. Ese caso ya lo cubre `TurnosExceptionHandler`.

### D5. Validación del horario al reprogramar
Antes de llamar a `TurnoService.reprogramar`, `GestionTurnoService` verifica que `nuevoInicio` esté en `DisponibilidadService.calcular(consultorio, prestacion, dia, dia)`. Así se aplican las mismas reglas que en la reserva pública: horario de atención, bloqueos, anticipación y horizonte.
- La prestación se carga con `findByIdAndActivaTrueAndReservableOnlineTrue`. Si ya no es reservable online, responde 409 con el contacto, y el paciente tiene que llamar.
- Si el horario está ocupado (o falla la exclusión de la base), responde 409 de tipo `/problems/horario-ocupado` **sin** `sobreturnoPosible`. Por eso el caso se maneja en `GestionTurnoExceptionHandler` y no en `TurnosExceptionHandler`.
- El GET devuelve `prestacionId` y `slug`. Con eso, C-16 consulta `GET /api/public/c/{slug}/disponibilidad` (C-14) y no hace falta un endpoint nuevo.

### D6. Recordatorio encolado al crear o reprogramar (decisión de la usuaria)
En `TurnoService.crear` y en `reprogramar`, después de emitir el token, se encola el `RECORDATORIO` con `programada_para = inicio − horas_recordatorio`, solo si ese instante es posterior a `clock.instant()`. El payload es el mismo que el de los otros emails del turno (`nombre`, `prestacion`, `fecha`, `hora`, `direccion`, `link`) más `limiteFecha` y `limiteHora`.

`encolarEmail` se generaliza para recibir `programadaPara` y el `turnoId` vinculado.

*Alternativas evaluadas y descartadas con la usuaria*:
- Una tarea que escanea turnos: no puede rearmar el link, porque el token en claro no se guarda.
- Borrar filas del outbox: se pierde el rastro.
- Rotar el token al recordar: el link del email de confirmación dejaría de funcionar.

### D7. Vínculo `notificacion → turno` protegido por consultorio
`NotificacionService` suma `encolarDeTurno(tipo, destinatario, payload, programadaPara, turnoId)`. Es un método aparte, como `encolarDeOferta`, para que `encolar` nunca reciba un `UUID`.
- En la base, la FK es compuesta: `(turno_id, consultorio_id) REFERENCES turno (id, consultorio_id)`. Así un turno de otro consultorio se rechaza en la base, y no solo en el código.
- Si `turno` no tiene un UNIQUE `(id, consultorio_id)`, V10 lo crea. La PK ya garantiza la unicidad, así que el índice es trivial.

### D8. Descarte en origen, con UPDATE condicional
En la misma transacción, `TurnoService.cancelar` y `reprogramar` llaman a `NotificacionService.descartarPendientes(turnoId, RECORDATORIO)`. El descarte es un UPDATE `estado = 'DESCARTADA' WHERE turno_id = ? AND tipo = ? AND estado = 'PENDIENTE' AND consultorio_id = <TenantContext>`.
- El UPDATE condicional es seguro frente al procesador: si una corrida tiene la fila bloqueada (`FOR UPDATE`), el UPDATE espera y vuelve a evaluar `estado = 'PENDIENTE'`. Si ya salió, no la toca.
- La condición explícita de consultorio cubre el caso en que el filtro de Hibernate no se aplique a un UPDATE masivo.
- Como el descarte vive en `TurnoService`, cubre todos los actores: panel, paciente y bloqueos (`TurnosAfectadosPorBloqueo` termina en `cancelar`).
- **Orden de locks (corrección posterior al Apply).** El procesador toma la notificación (`FOR UPDATE`) y después actualiza el turno (`marcarRecordatorioEnviado`). Si `cancelar` o `reprogramar` modificaban el turno antes del descarte, los locks quedaban cruzados y PostgreSQL abortaba una transacción con `40P01` (reproducido con dos hilos). Regla: **notificación primero, turno después**. Por eso `descartarPendientes` es lo primero que hacen `cancelar` y `reprogramar`, antes de `cargar` el turno. Va antes de `cargar` y no solo antes de modificar, porque su `clearAutomatically` desacoplaría la entidad ya cargada y perdería el cambio de estado.

### D9. Re-verificación en el procesador con un puerto, sin dependencia inversa
`notificaciones` define una interfaz `VerificadorTurno` con dos métodos:
- `boolean activo(UUID turnoId, Instant ahora)`: el turno está `RESERVADO` o `CONFIRMADO` y `inicio > ahora`.
- `void marcarRecordatorioEnviado(UUID turnoId, Instant)`.

`turnos` la implementa. Así se respeta la dirección de dependencias actual (`turnos → notificaciones`), sin SQL de `turno` dentro de `notificaciones`.

En `ProcesadorNotificaciones.enviar`, si el tipo es `RECORDATORIO` y hay `turnoId`:
- Si el turno no está activo → `n.descartar()`. No envía y no suma a `enviados`.
- Si el envío sale → en la misma transacción, marca `ENVIADA` y `recordatorio_enviado_at`.
- Si el envío falla → registra el fallo como hoy y no marca el turno.

El procesador corre en modo sistema, así que la implementación lee el turno sin filtro de tenant. Es la excepción documentada en `ProcesadorNotificaciones`.

### D10. Migración `V10__recordatorios.sql`
El número es **provisional**: hay que reservarlo en `CHANGES.md` antes del PR. La migración:
1. `ALTER TABLE notificacion ADD COLUMN turno_id uuid`.
2. Crea el UNIQUE `(id, consultorio_id)` en `turno` si no existe y agrega `notificacion_turno_fk (turno_id, consultorio_id) REFERENCES turno (id, consultorio_id)`.
3. `DROP CONSTRAINT notificacion_estado_check` y vuelve a crearlo con `'DESCARTADA'`. Antes, la implementación confirma el nombre real con `pg_constraint`.
4. Crea el índice parcial `notificacion_turno_pendiente_idx (turno_id) WHERE estado = 'PENDIENTE'`.

`notificacion_enviada` (`ENVIADA ⇔ enviada_at`) no cambia: una `DESCARTADA` no tiene `enviada_at`.

`EstadoNotificacion` suma `DESCARTADA` y `Notificacion` suma `turnoId` y `descartar()`. Solo se puede descartar desde `PENDIENTE`; si no, lanza `IllegalStateException`.

### D11. Auditoría del actor paciente
Las tres acciones auditan desde `TurnoService`, como hoy. Para identificar el canal, `TurnoService` suma sobrecargas con un `OrigenCambio` (`PANEL` | `LINK_PACIENTE`) que se agrega a `detalle` como `origen`. Las llamadas existentes usan `PANEL` y no cambia su comportamiento observable. El actor (`usuario`) queda `null`, porque la ruta es anónima. Nunca se audita el token.

### D12. Plantillas
`templates/email/recordatorio.html` (con `_layout.html`) y `recordatorio.txt`. Muestran fecha, hora, prestación, dirección, botón o link "Gestionar mi turno" y la frase "Podés cancelar o reprogramar hasta el {limiteFecha} a las {limiteHora}". No llevan imágenes remotas (KB 11). Se siguen las plantillas existentes de `reserva_confirmada`.

## Risks / Trade-offs

- [El token viaja en el path y puede aparecer en logs de acceso o de errores] → Verificar que el log de acceso de Tomcat esté apagado y que ningún handler loguee la URI. Un test de log cubre la consulta y las acciones (spec "Respuestas públicas sin datos sensibles"). `Referrer-Policy` es responsabilidad de C-16.
- [Cambiar `horas_recordatorio` no reprograma los recordatorios ya encolados] → Es un trade-off aceptado al elegir encolar al reservar. Se documenta en la pestaña Reglas (C-09) como "aplica a turnos nuevos".
- [La disponibilidad excluye el horario que ocupa el propio turno, así que no se puede mover a un horario que se superpone con el actual (p. ej., 15 min más tarde)] → Limitación aceptada en v1. El paciente puede reprogramar a otro horario o llamar. Si molesta, se excluye el propio turno al calcular la disponibilidad, como cambio aparte.
- [V10 puede chocar con otra rama que tome el mismo número] → Reservar V10 en `CHANGES.md` antes de abrir el PR. Flyway falla en el CI si hay duplicados.
- [El `payload` de `RECORDATORIO` guarda el link con el token en claro durante días] → Ya pasa con `RESERVA_CONFIRMADA`. Se acepta mientras el outbox sea la única fuente del link. Una posible purga del payload después del envío queda fuera de alcance.
- [Los tests de integración (Testcontainers) no corren en local] → Por la regla del proyecto, el handoff y el PR lo dicen. Los tests puros (`VentanaGestion`, cálculo de `programada_para`) sí corren con `./gradlew test`.

## Migration Plan

1. Reservar `V10` en `CHANGES.md` (ficha C-15) y verificar que ninguna rama abierta use ese número.
2. V10 es aditiva (columna nullable, constraint más amplio, índice). No requiere backfill: los turnos ya existentes no tienen recordatorio encolado, y C-15 no los rellena (ver Open Questions).
3. Rollback: una migración nueva que revierta. Antes, las `DESCARTADA` tienen que pasar a otro estado o borrarse. Nunca se edita V10 después de fusionada.

## Open Questions

- **Consultorio suspendido**: la spec no lo distingue. Hoy el GET y las acciones funcionarían igual, y el outbox no envía emails de consultorios suspendidos. Si el equipo decide bloquear las acciones, se suma un requisito en un change aparte, sin cambiar la estructura de este.
- **Backfill de recordatorios** para los turnos creados antes de C-15: en local no hay datos productivos (DD-17), así que se omite. Si hiciera falta, sería un script aparte.
- **Cancelar no revoca el token**: después de cancelar, el link muestra el turno `CANCELADO`, sin acciones. Es un supuesto razonable y no lo contradice la KB, pero conviene confirmarlo con el equipo.
