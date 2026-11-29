package ar.turnos.turnos.publico;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Confirmación de la reserva: sin DNI ni token de gestión (el token solo viaja por email). */
public record ReservaResponse(UUID id, OffsetDateTime inicio, OffsetDateTime fin, String prestacion) {
}
