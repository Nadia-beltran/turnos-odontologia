package ar.turnos.reportes;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Rango de fechas locales inclusivas pasado a {@code [desde, hasta)} en UTC según la zona del consultorio (design D1). */
record Periodo(Instant desde, Instant hasta) {

    static Periodo de(LocalDate desde, LocalDate hasta, ZoneId zona, int maxDias) {
        if (hasta.isBefore(desde) || ChronoUnit.DAYS.between(desde, hasta) >= maxDias) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "El rango debe ir de una fecha a otra igual o posterior, de hasta " + maxDias + " días.");
        }
        return new Periodo(desde.atStartOfDay(zona).toInstant(), hasta.plusDays(1).atStartOfDay(zona).toInstant());
    }
}
