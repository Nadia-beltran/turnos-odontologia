package ar.turnos.turnos;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Optional;

/** Cálculos puros del recordatorio (C-15 D6): sin base ni reloj propio, para poder probar el borde y la zona. */
final class PlanRecordatorio {

    private static final Locale ES_AR = Locale.forLanguageTag("es-AR");
    static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", ES_AR);
    static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm", ES_AR);

    /** Fecha y hora del límite ya formateadas en la zona del consultorio. */
    record Limite(String fecha, String hora) {
    }

    private PlanRecordatorio() {
    }

    /** {@code inicio − horasRecordatorio}, o vacío si ese instante ya pasó (o es ahora): no se encola (RN-NO-02). */
    static Optional<Instant> programadaPara(Instant inicio, int horasRecordatorio, Instant ahora) {
        Instant salida = inicio.minus(Duration.ofHours(horasRecordatorio));
        return salida.isAfter(ahora) ? Optional.of(salida) : Optional.empty();
    }

    static Limite limite(Instant inicio, ZoneId zona) {
        ZonedDateTime limite = inicio.minus(VentanaGestion.ANTICIPACION).atZone(zona);
        return new Limite(FECHA.format(limite), HORA.format(limite));
    }
}
