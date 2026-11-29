package ar.turnos.consultorio;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.UUID;

/** Bloqueo con los instantes en ISO-8601 con el desplazamiento de la zona del consultorio (RN-EX-02). */
public record BloqueoResponse(UUID id, OffsetDateTime inicio, OffsetDateTime fin, TipoBloqueo tipo, String motivo) {

    static BloqueoResponse de(Bloqueo b, ZoneId zona) {
        return new BloqueoResponse(b.getId(), b.getInicio().atZone(zona).toOffsetDateTime(),
                b.getFin().atZone(zona).toOffsetDateTime(), b.getTipo(), b.getMotivo());
    }
}
