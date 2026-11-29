package ar.turnos.clinica;

import java.time.Instant;
import java.util.UUID;

public record EvolucionResponse(UUID id, UUID pacienteId, UUID turnoId, String texto, UUID autorId, Instant createdAt,
        UUID rectificaId, boolean rectificada) {

    static EvolucionResponse de(EvolucionClinica e, boolean rectificada) {
        return new EvolucionResponse(e.getId(), e.getPacienteId(), e.getTurnoId(), e.getTexto(), e.getAutorId(),
                e.getCreatedAt(), e.getRectificaId(), rectificada);
    }
}
