# Tasks

> Strict TDD: cada tarea arranca con el test en rojo. Los tests `*IntegrationTest` (Testcontainers) se omiten en local y los valida el CI (`backend.yml`). El handoff y el PR tienen que decirlo. En local se verifica con `./gradlew test` en `backend/`.

## 1. Preparación y migración V10

- [x] 1.1 Reservar `V10__recordatorios.sql` en la ficha C-15 de `CHANGES.md`, después de confirmar que ninguna rama abierta usa V10 (design D10). Se verifica con la línea de la ficha que nombra la migración.
- [x] 1.2 Confirmar el nombre real del CHECK de `notificacion.estado` y si existe un UNIQUE `(id, consultorio_id)` en `turno` (leyendo V4 y V7). Registrar el resultado en el comentario de cabecera de V10.
- [x] 1.3 Escribir primero `RecordatoriosSchemaIntegrationTest`:
  - `DESCARTADA` se acepta y un estado desconocido se rechaza.
  - Una `DESCARTADA` con `enviada_at` se rechaza.
  - `turno_id` de otro consultorio se rechaza por la FK compuesta.
  - `turno_id` nulo se acepta.

  Después crear `V10__recordatorios.sql` (D10). Se verifica con el test en el CI y con `./gradlew test` en verde en local.

## 2. Outbox: estado DESCARTADA y vínculo con el turno

- [x] 2.1 `Notificacion`: sumar `turnoId` y `descartar()`, que solo funciona desde `PENDIENTE` (si no, `IllegalStateException`). `EstadoNotificacion`: sumar `DESCARTADA`. Se verifica con un test unitario: pendiente → descartada; enviada → excepción.
- [x] 2.2 `NotificacionService.encolarDeTurno(...)` y `descartarPendientes(turnoId, tipo)`, el segundo con UPDATE condicional por `estado = 'PENDIENTE'` y por el consultorio del `TenantContext` (D7, D8). Se verifica con `NotificacionServiceIntegrationTest`:
  - Encola con vínculo.
  - Descarta solo las pendientes del turno y del tipo.
  - No toca otro consultorio.
  - Una `ENVIADA` sigue `ENVIADA`.
- [x] 2.3 Definir el puerto `VerificadorTurno` en `notificaciones` y usarlo en `ProcesadorNotificaciones.enviar` para `RECORDATORIO` con `turnoId`: descarta si el turno está inactivo, y al enviar marca `recordatorio_enviado_at` en la misma transacción (D9). Se verifica con `ProcesadorNotificacionesIntegrationTest`:
  - Un turno cancelado queda `DESCARTADA` y no le llega nada a Mailpit o GreenMail.
  - Un turno activo queda enviado y marcado.
  - Un fallo SMTP no marca el turno.
  - Una descartada no cuenta para la cuota.
- [x] 2.4 Revisar los usos de `EstadoNotificacion` (switch, listados de fallidas del panel) para que `DESCARTADA` no aparezca como fallida. Se verifica con un grep sin switch incompletos y con los tests de notificaciones existentes en verde.

## 3. Recordatorio en el ciclo de vida del turno

- [x] 3.1 Escribir la función pura que calcula `programada_para` (`inicio − horas_recordatorio`, o vacío si ya pasó) y el límite de cancelación (`inicio − 24h`) formateado en la zona del consultorio. Se verifica con un test unitario: 48 h, 25 h, reserva a 30 h con 48 configuradas (sin recordatorio) y zona `America/Argentina/Buenos_Aires`.
- [x] 3.2 `TurnoService.crear` y `reprogramar`: encolar `RECORDATORIO` vinculado al turno con el link del token recién emitido y `limiteFecha` y `limiteHora` (D6). Se verifica con `TurnoServiceIntegrationTest`:
  - Alta con más de 48 h → recordatorio programado.
  - Alta a 30 h → ninguno.
  - Reprogramación → recordatorio del turno nuevo.
  - Alta rechazada por horario ocupado → ninguna notificación.
  - Payload sin DNI.
- [x] 3.3 `TurnoService.cancelar` y `reprogramar`: llamar a `descartarPendientes(turnoId, RECORDATORIO)` en la misma transacción (D8). Se verifica con `TurnoServiceIntegrationTest`:
  - Cancelación desde el panel → `DESCARTADA`.
  - Reprogramación fallida → el recordatorio original sigue `PENDIENTE`.
  - Cancelación por bloqueo → `DESCARTADA`.
- [x] 3.4 Implementar `VerificadorTurno` en `turnos` (lectura en modo sistema y marca de `recordatorio_enviado_at`). Se verifica con el test de 2.3 en verde contra la implementación real.
- [x] 3.5 Crear las plantillas `recordatorio.html` y `recordatorio.txt` (D12). Se verifica con `PlantillasEmailTest`: se renderizan las dos versiones con link y límite, sin imágenes remotas, y `plantillas.existen(RECORDATORIO)` da verdadero.

## 4. Token: consultorio en el rechazo

- [x] 4.1 `TokenGestionInvalidoException` con `consultorioId` nullable y `TokenService.resolver` que lo completa si el token es revocado o vencido (D2). Se verifica con `TokenServiceIntegrationTest`: revocado e inicio exacto → consultorio A; inexistente → `null`. Los escenarios existentes siguen en verde.

## 5. API pública de gestión por token

- [x] 5.1 Escribir `VentanaGestion.permiteModificar(inicio, ahora)` y el cálculo de `AccionesPermitidas` (D3). Se verifica con un test unitario:
  - 24 h y 1 min → permite.
  - Exactamente 24 h → no permite.
  - 23 h → solo confirmar.
  - Turno `CANCELADO` → ninguna acción.
  - Caso Buenos Aires: el día 9 a las 09:30 local, para un turno del día 10 a las 09:00 → no permite.
- [x] 5.2 Crear `GestionTurnoController`, `GestionTurnoService` y DTOs con `GET /api/public/turnos/{token}`, resueltos dentro de `TenantContext.ejecutarCon` (D1). Se verifica con `GestionTurnoApiIntegrationTest`:
  - 200 con estado, offset `-03:00`, prestación (id y nombre), contacto, slug y acciones.
  - La respuesta no contiene DNI, datos clínicos ni el token.
- [x] 5.3 Crear `GestionTurnoExceptionHandler`: 404 `/problems/link-no-valido` con `motivo` y contacto opcional, 409 `/problems/fuera-de-plazo` con contacto, y 409 `/problems/horario-ocupado` sin `sobreturnoPosible` (D2, D3, D5). Se verifica con `GestionTurnoApiIntegrationTest`: token revocado, vencido e inexistente.
- [x] 5.4 Implementar `POST .../confirmar` con la sobrecarga de auditoría `OrigenCambio.LINK_PACIENTE` (D4, D11). Se verifica con `GestionTurnoApiIntegrationTest`:
  - Primera confirmación → una auditoría.
  - Repetida → 200 sin auditoría nueva ni notificación.
  - Turno cancelado → 409.
  - Token vencido → 404 `VENCIDO`.
- [x] 5.5 Implementar `POST .../cancelar`, con el chequeo de idempotencia antes del de plazo (D4). Se verifica con `GestionTurnoApiIntegrationTest`:
  - Dentro del plazo → 200, `cancelado_por = PACIENTE`, `TurnoLiberado`, `TURNO_CANCELADO` y recordatorio `DESCARTADA`.
  - En el borde exacto de 24 h → 409 con contacto y sin cambios.
  - Repetida → 200 sin un segundo email ni un segundo evento.
- [x] 5.6 Implementar `POST .../reprogramar {nuevoInicio}`, validado con `DisponibilidadService` y la prestación reservable online (D5), y con una respuesta sin token. Se verifica con `GestionTurnoApiIntegrationTest`:
  - Éxito → original `REPROGRAMADO`, token viejo revocado, `TURNO_REPROGRAMADO` con un link que resuelve al nuevo y respuesta sin token.
  - Horario ocupado → 409 con el original intacto y el token vigente.
  - Fuera del horario de atención → 409.
  - Reintento con el token viejo → 404 `REVOCADO`.
  - Fuera de plazo → 409.
- [x] 5.7 Comprobar que las rutas nuevas quedan bajo el límite de tasa existente y sin sesión ni CSRF, igual que `/api/public/c/**`, y que no se loguea la URI con el token. Se verifica con `GestionTurnoApiIntegrationTest`: 429 al superar el límite; la salida del log capturada no contiene el token ni el DNI.

## 6. Integración y entrega

- [x] 6.1 Correr `./gradlew test` en `backend/` y dejar la salida en el handoff, aclarando que los `*IntegrationTest` corren solo en el CI. Se verifica con el build en verde en local.
- [x] 6.2 Escribir `knowledge-base/entrega/C-15.md` con lo hecho, cómo se verificó, qué sigue (C-16 consume `prestacionId` y `slug` del GET) y las decisiones abiertas de `design.md` (consultorio suspendido, backfill, cancelar sin revocar el token). Se verifica con el archivo presente y enlazado desde el PR.

## Workflow follow-up

- Abrir el PR con Conventional Commits `feat(C-15): …`, sin co-autoría de IA y solo con autorización de la persona.
- Al fusionar: marcar `[x]` en la ficha C-15 de `CHANGES.md` y archivar el change con `/opsx:archive`.
