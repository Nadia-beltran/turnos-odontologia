package ar.turnos.turnos;

import java.util.EnumSet;
import java.util.Set;

/** Estados del turno y sus transiciones válidas (RN-TU-01, design D3). */
public enum TurnoEstado {
    RESERVADO, CONFIRMADO, CANCELADO, REPROGRAMADO, ATENDIDO, AUSENTE;

    /** Los que ocupan el horario del sillón (RN-AG-01). */
    public static final Set<TurnoEstado> ACTIVOS = EnumSet.of(RESERVADO, CONFIRMADO, ATENDIDO, AUSENTE);

    public boolean esActivo() {
        return ACTIVOS.contains(this);
    }

    public boolean puedePasarA(TurnoEstado destino) {
        return switch (this) {
            case RESERVADO -> destino != RESERVADO;
            case CONFIRMADO -> destino == CANCELADO || destino == REPROGRAMADO || destino == ATENDIDO || destino == AUSENTE;
            case ATENDIDO -> destino == AUSENTE;
            case AUSENTE -> destino == ATENDIDO;
            case CANCELADO, REPROGRAMADO -> false;
        };
    }
}
