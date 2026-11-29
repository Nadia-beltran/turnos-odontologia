package ar.turnos.consultorio;

import java.time.Instant;
import java.util.List;

/**
 * Puerto que completa C-10 (design D6): turnos activos del consultorio del contexto que se superponen con el rango.
 * Quien implemente el puerto en {@code ar.turnos.turnos} debe borrar {@link SinTurnosAfectados}.
 */
public interface TurnosAfectadosPorBloqueo {

    List<TurnoAfectado> buscar(Instant inicio, Instant fin);
}
