package ar.turnos.consultorio;

import java.util.List;

/** Respuesta del alta: el bloqueo y los turnos que quedan afectados (no se cancelan, RN-AG-06). */
public record BloqueoCreadoResponse(BloqueoResponse bloqueo, List<TurnoAfectado> turnosAfectados) {
}
