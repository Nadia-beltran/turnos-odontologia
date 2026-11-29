package ar.turnos.agenda;

import java.time.Instant;

/** Intervalo semiabierto [inicio, fin): tocar el borde no cuenta como superposición. */
public record Intervalo(Instant inicio, Instant fin) {

    boolean seSuperpone(Instant otroInicio, Instant otroFin) {
        return inicio.isBefore(otroFin) && fin.isAfter(otroInicio);
    }
}
