package ar.turnos.turnos.gestion;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Turno nuevo tras reprogramar. Sin token: el link nuevo viaja solo en el email {@code TURNO_REPROGRAMADO} (RN-SG-01). */
public record ReprogramacionResponse(String estado, OffsetDateTime inicio, OffsetDateTime fin, UUID prestacionId,
        String prestacion) {
}
