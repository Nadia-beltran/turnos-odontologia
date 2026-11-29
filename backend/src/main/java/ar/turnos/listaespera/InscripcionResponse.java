package ar.turnos.listaespera;

import java.time.LocalDate;
import java.util.UUID;

/** Respuesta de la inscripción pública: sin DNI, token ni consultorio. */
public record InscripcionResponse(UUID id, LocalDate fechaDesde, LocalDate fechaHasta, UUID prestacionId) {
}
