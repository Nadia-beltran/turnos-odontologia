package ar.turnos.clinica;

import java.time.Instant;
import java.util.UUID;

public record RegistroOdontogramaResponse(UUID id, UUID pacienteId, int pieza, CaraDental cara, EstadoPieza estado,
        SituacionPieza situacion, String nota, UUID registradoPor, Instant registradoAt, UUID reemplazaId) {

    static RegistroOdontogramaResponse de(OdontogramaRegistro r) {
        return new RegistroOdontogramaResponse(r.getId(), r.getPacienteId(), r.getPieza(), r.getCara(), r.getEstado(),
                r.getSituacion(), r.getNota(), r.getRegistradoPor(), r.getRegistradoAt(), r.getReemplazaId());
    }
}
