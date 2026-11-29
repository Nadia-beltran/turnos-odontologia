package ar.turnos.turnos.publico;

import java.text.Normalizer;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;

import ar.turnos.consultorio.EstadoConsultorio;
import ar.turnos.consultorio.PlanConsultorio;

/** Reglas puras de la reserva pública (sin base ni Spring), para probarlas sin Docker. */
final class ReglasReserva {

    static final int MAX_DIAS_RANGO = 31;

    private ReglasReserva() {
    }

    /** RN-RE-04: sin distinguir mayúsculas, tildes ni espacios sobrantes. */
    static boolean apellidoIgual(String guardado, String ingresado) {
        return normalizar(guardado).equals(normalizar(ingresado));
    }

    private static String normalizar(String apellido) {
        String sinMarcas = Normalizer.normalize(apellido, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return sinMarcas.toLowerCase(Locale.ROOT).strip().replaceAll("\\s+", " ");
    }

    /** RN-MT-03 y RN-PL-01: consultorio activo y, en el plan gratuito, por debajo del límite mensual. */
    static boolean aceptaReservas(EstadoConsultorio estado, PlanConsultorio plan, long reservasOnlineDelMes, int limiteGratuito) {
        return estado == EstadoConsultorio.ACTIVO && (plan == PlanConsultorio.PAGO || reservasOnlineDelMes < limiteGratuito);
    }

    /** Primer instante del mes calendario de {@code ahora} en la zona del consultorio. */
    static Instant inicioDelMes(Instant ahora, ZoneId zona) {
        return ahora.atZone(zona).toLocalDate().withDayOfMonth(1).atStartOfDay(zona).toInstant();
    }

    static boolean rangoValido(LocalDate desde, LocalDate hasta) {
        return !hasta.isBefore(desde) && ChronoUnit.DAYS.between(desde, hasta) < MAX_DIAS_RANGO;
    }

    /** RN-RE-05: hasta {@code max} inicios libres distintos del pedido. */
    static List<Instant> alternativas(List<Instant> libres, Instant pedido, int max) {
        return libres.stream().filter(i -> !i.equals(pedido)).limit(max).toList();
    }
}
