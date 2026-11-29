package ar.turnos.consultorio;

import java.time.LocalDateTime;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Inicio y fin en la hora local del consultorio, sin desplazamiento (design D5). */
public record BloqueoRequest(
        @NotNull LocalDateTime inicio,
        @NotNull LocalDateTime fin,
        @NotNull TipoBloqueo tipo,
        @Size(max = 120) String motivo) {
}
