package ar.turnos.listaespera;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/** Reglas puras de la inscripción (RN-LE-01), sin base ni Spring, para probarlas sin Docker. */
final class ReglasListaEspera {

    private ReglasListaEspera() {
    }

    /** Hoy en la zona del consultorio. */
    static LocalDate hoy(Instant ahora, ZoneId zona) {
        return ahora.atZone(zona).toLocalDate();
    }

    /** {@code desde <= hasta}, {@code desde} no anterior a hoy y {@code hasta} no posterior a hoy más el horizonte. */
    static boolean rangoValido(LocalDate desde, LocalDate hasta, LocalDate hoy, int horizonteDias) {
        return !hasta.isBefore(desde) && !desde.isBefore(hoy) && !hasta.isAfter(hoy.plusDays(horizonteDias));
    }

    /** Campo del rango que falla, para el error 400; {@code null} si es válido. */
    static String campoInvalido(LocalDate desde, LocalDate hasta, LocalDate hoy, int horizonteDias) {
        if (hasta.isAfter(hoy.plusDays(horizonteDias)) || hasta.isBefore(hoy)) {
            return "fechaHasta";
        }
        return desde.isBefore(hoy) || desde.isAfter(hasta) ? "fechaDesde" : null;
    }
}
