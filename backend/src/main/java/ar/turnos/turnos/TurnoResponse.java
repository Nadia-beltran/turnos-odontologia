package ar.turnos.turnos;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.UUID;

/** Turno de la agenda con los instantes en la zona del consultorio (RN-EX-02) y la marca de pendiente (RN-AS-01). */
public record TurnoResponse(UUID id, OffsetDateTime inicio, OffsetDateTime fin, TurnoEstado estado, boolean esSobreturno,
        OrigenTurno origen, UUID pacienteId, String pacienteNombre, String pacienteApellido, UUID prestacionId,
        String prestacionNombre, boolean pendienteRegistrar) {

    static TurnoResponse de(TurnoVista t, ZoneId zona, Instant ahora) {
        boolean pendiente = (t.estado() == TurnoEstado.RESERVADO || t.estado() == TurnoEstado.CONFIRMADO)
                && !ahora.isBefore(t.inicio());
        return new TurnoResponse(t.id(), t.inicio().atZone(zona).toOffsetDateTime(), t.fin().atZone(zona).toOffsetDateTime(),
                t.estado(), t.esSobreturno(), t.origen(), t.pacienteId(), t.pacienteNombre(), t.pacienteApellido(),
                t.prestacionId(), t.prestacionNombre(), pendiente);
    }
}
