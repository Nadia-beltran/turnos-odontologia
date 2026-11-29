package ar.turnos.listaespera;

import java.time.Instant;
import java.util.UUID;

/** Oferta en el panel (US-053): estado, horario, prestación y cantidad de envíos; sin tokens ni destinatarios. */
public record OfertaPanel(UUID id, Instant inicio, Instant fin, String prestacion, EstadoOferta estado, UUID turnoAsignadoId,
        long envios) {
}
