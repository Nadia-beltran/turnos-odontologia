package ar.turnos.listaespera;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Fila del panel (US-053): nombre y apellido del paciente, nunca DNI ni token. */
public record InscripcionPanel(UUID id, UUID pacienteId, String nombre, String apellido, String prestacion, LocalDate fechaDesde,
        LocalDate fechaHasta, Instant creadaAt) {
}
