package ar.turnos.turnos;

import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import ar.turnos.consultorio.TurnoAfectado;
import ar.turnos.consultorio.TurnosAfectadosPorBloqueo;

/** Implementa el puerto de C-08 (design D11): turnos activos del consultorio del contexto que cruzan el bloqueo. */
@Component
class TurnosAfectadosPorBloqueoJpa implements TurnosAfectadosPorBloqueo {

    private final TurnoRepository turnos;

    TurnosAfectadosPorBloqueoJpa(TurnoRepository turnos) {
        this.turnos = turnos;
    }

    @Override
    @Transactional(readOnly = true)
    public List<TurnoAfectado> buscar(Instant inicio, Instant fin) {
        return turnos.afectadosEntre(inicio, fin);
    }
}
