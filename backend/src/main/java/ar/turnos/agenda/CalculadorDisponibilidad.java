package ar.turnos.agenda;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import ar.turnos.consultorio.HorarioAtencion;

/** Cálculo puro de RN-AG-04 y RN-AG-05, sin base de datos ni reloj propio. */
public final class CalculadorDisponibilidad {

    // shortcut: paso fijo (SU-10), hacerlo configurable por consultorio si lo piden.
    static final Duration PASO = Duration.ofMinutes(15);

    private CalculadorDisponibilidad() {
    }

    /**
     * Inicios disponibles (UTC, ordenados) para un turno de {@code duracionMin}. {@code desde} y {@code hasta} son fechas
     * locales de {@code zona}, ambas inclusivas.
     */
    public static List<Instant> calcular(ZoneId zona, List<HorarioAtencion> franjas, List<Intervalo> bloqueos,
            List<Intervalo> turnos, int duracionMin, LocalDate desde, LocalDate hasta, Instant ahora, int anticipacionMin,
            int horizonteDias) {
        Instant primero = ahora.plus(Duration.ofMinutes(anticipacionMin));
        Instant ultimo = ahora.plus(Duration.ofDays(horizonteDias));
        LocalDate tope = ultimo.atZone(zona).toLocalDate();
        Duration duracion = Duration.ofMinutes(duracionMin);

        List<Instant> resultado = new ArrayList<>();
        for (LocalDate dia = desde; !dia.isAfter(hasta) && !dia.isAfter(tope); dia = dia.plusDays(1)) {
            for (HorarioAtencion f : franjas) {
                if (f.getDiaSemana() != dia.getDayOfWeek().getValue()) {
                    continue;
                }
                Instant finFranja = dia.atTime(f.getHoraFin()).atZone(zona).toInstant();
                for (Instant inicio = dia.atTime(f.getHoraInicio()).atZone(zona).toInstant(); !inicio.plus(duracion)
                        .isAfter(finFranja); inicio = inicio.plus(PASO)) {
                    Instant fin = inicio.plus(duracion);
                    if (!inicio.isBefore(primero) && !inicio.isAfter(ultimo) && libre(inicio, fin, bloqueos)
                            && libre(inicio, fin, turnos)) {
                        resultado.add(inicio);
                    }
                }
            }
        }
        return resultado.stream().distinct().sorted().toList();
    }

    private static boolean libre(Instant inicio, Instant fin, List<Intervalo> ocupados) {
        return ocupados.stream().noneMatch(o -> o.seSuperpone(inicio, fin));
    }
}
