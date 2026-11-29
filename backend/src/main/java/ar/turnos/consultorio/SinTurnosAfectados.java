package ar.turnos.consultorio;

import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Component;

// shortcut: lista vacía hasta que exista la tabla turno; C-10 implementa TurnosAfectadosPorBloqueo y borra esta clase
@Component
class SinTurnosAfectados implements TurnosAfectadosPorBloqueo {

    @Override
    public List<TurnoAfectado> buscar(Instant inicio, Instant fin) {
        return List.of();
    }
}
