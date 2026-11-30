# Proposal

## Why

Hoy el paciente recibe el link `/t/{token}` en el email de confirmación (C-12, C-14), pero el link todavía no hace nada: no hay API pública para confirmar, cancelar ni reprogramar. Tampoco sale ningún recordatorio, porque ningún change encola `RECORDATORIO` y no existe su plantilla. Sin estas piezas no se puede atacar el ausentismo (épica 5), y C-16 (páginas del paciente) queda bloqueado.

## What Changes

- API pública por token, sin sesión, dentro de `/api/public/**`, que ya tiene el límite de tasa de C-14:
  - `GET /api/public/turnos/{token}` devuelve fecha, hora, prestación, datos de contacto del consultorio y las acciones permitidas. Nunca devuelve datos clínicos ni DNI (RN-SG-06).
  - `POST /api/public/turnos/{token}/confirmar`: idempotente y permitido hasta el inicio del turno (RN-TU-03, RN-EX-01).
  - `POST /api/public/turnos/{token}/cancelar`: solo si faltan más de 24 h. Es idempotente ante un reintento con el mismo token. Libera el horario y encola `TURNO_CANCELADO` (RN-TU-06).
  - `POST /api/public/turnos/{token}/reprogramar {nuevoInicio}`: solo si faltan más de 24 h. Es atómico y rota el token (RN-TU-05, RN-TU-07). Si el horario está ocupado, responde 409 y el original queda intacto.
  - Con 24 h o menos, cancelar y reprogramar responden 409 con el contacto del consultorio.
  - Un token inexistente, revocado o vencido se rechaza con Problem Details. El contacto del consultorio va en la respuesta cuando se lo puede resolver.
- Recordatorios (RN-NO-02, DD-12):
  - Al crear o reprogramar un turno se encola `RECORDATORIO` con `programada_para = inicio − horas_recordatorio` y el link de gestión vigente.
  - Si el turno se reservó con menos antelación que `horas_recordatorio`, no se encola.
  - Al cancelar o reprogramar se descarta el recordatorio pendiente del turno.
  - Antes de enviar un recordatorio, el outbox vuelve a verificar que el turno siga activo. Si no lo está, lo descarta.
  - Al enviarlo, marca `turno.recordatorio_enviado_at`.
- Plantillas `recordatorio.html` y `recordatorio.txt`. Aclaran hasta cuándo se puede cancelar.
- Migración nueva `V10`: agrega `notificacion.turno_id` (FK nullable) y el estado `DESCARTADA` en el CHECK de `notificacion.estado`. El número **no está reservado** en `CHANGES.md`: hay que reservarlo antes de fusionar.

## Capabilities

### New Capabilities
- `appointment-self-service`: el paciente gestiona su turno con el link del email (consulta, confirmación, cancelación y reprogramación), con la ventana de 24 h y la respuesta ante un link no válido.
- `appointment-reminders`: programación, descarte y re-verificación del recordatorio por turno según `horas_recordatorio`.

### Modified Capabilities
- `email-notifications`: suma el estado `DESCARTADA` y la re-verificación del turno antes de enviar un recordatorio. Una notificación descartada no se envía ni se reintenta, y no cuenta para la cuota.
- `appointment-tokens`: la resolución de un token revocado o vencido identifica también el consultorio, para poder mostrar su contacto.

## Impact

- **Código**:
  - `backend/src/main/java/ar/turnos/turnos/gestion/` (nuevo: controller, servicio, DTOs y handler de errores).
  - `TurnoService` (encolar y descartar el recordatorio).
  - `TokenService` y `TokenGestionInvalidoException` (consultorio en el rechazo).
  - `ar/turnos/notificaciones/` (`Notificacion`, `EstadoNotificacion`, `NotificacionService`, `ProcesadorNotificaciones`).
  - `templates/email/recordatorio.*`.
- **Base**: migración `V10__recordatorios.sql`. No toca migraciones ya fusionadas.
- **APIs**: cuatro endpoints públicos nuevos. No cambia ningún contrato existente; el panel (C-13) y la reserva (C-14) siguen igual.
- **Dependencias**: ninguna librería nueva. Habilita C-16 (`/t/{token}`).
- **Governance**: ALTO (tokens, datos del paciente, outbox). Se implementa con revisión previa y con los tests críticos de la ficha: borde de 24 h con zona horaria, idempotencia y token revocado o vencido.
