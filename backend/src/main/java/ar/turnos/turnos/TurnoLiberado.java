package ar.turnos.turnos;

import java.time.Instant;
import java.util.UUID;

/**
 * Aviso de que un turno pasó a {@code CANCELADO} o {@code REPROGRAMADO} y liberó su horario (RN-TU-06, design D8).
 * Se publica dentro de la transacción: quien reacciona usa {@code @TransactionalEventListener(AFTER_COMMIT)} (C-17).
 *
 * @param motivo {@link TurnoEstado#CANCELADO} o {@link TurnoEstado#REPROGRAMADO}
 */
public record TurnoLiberado(UUID consultorioId, UUID turnoId, UUID sillonId, UUID pacienteId, UUID prestacionId,
        Instant inicio, Instant fin, boolean esSobreturno, TurnoEstado motivo) {

    static TurnoLiberado de(Turno t) {
        return new TurnoLiberado(t.getConsultorioId(), t.getId(), t.getSillonId(), t.getPacienteId(), t.getPrestacionId(),
                t.getInicio(), t.getFin(), t.isEsSobreturno(), t.getEstado());
    }
}
