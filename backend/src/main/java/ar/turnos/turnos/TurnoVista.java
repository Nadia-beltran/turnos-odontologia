package ar.turnos.turnos;

import java.time.Instant;
import java.util.UUID;

/** Proyección de un turno con lo mínimo del paciente y la prestación que muestra la agenda (sin DNI ni contacto). */
public record TurnoVista(UUID id, Instant inicio, Instant fin, TurnoEstado estado, boolean esSobreturno, OrigenTurno origen,
        UUID pacienteId, String pacienteNombre, String pacienteApellido, UUID prestacionId, String prestacionNombre) {
}
