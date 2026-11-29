package ar.turnos.consultorio;

import java.time.Instant;
import java.util.List;

/**
 * Puerto que completa C-10 (design D6): turnos activos del consultorio del contexto que se superponen con el rango.
 * Lo implementa {@code ar.turnos.turnos.TurnosAfectadosPorBloqueoJpa} (C-10).
 */
public interface TurnosAfectadosPorBloqueo {

    List<TurnoAfectado> buscar(Instant inicio, Instant fin);
}
