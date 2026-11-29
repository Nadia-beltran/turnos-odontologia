package ar.turnos.turnos;

import java.time.LocalDateTime;
import java.util.UUID;

import jakarta.validation.constraints.NotNull;

/** Carga manual: inicio en la hora local del consultorio, sin desplazamiento. */
public record TurnoRequest(@NotNull UUID pacienteId, @NotNull UUID prestacionId, @NotNull LocalDateTime inicio,
        boolean esSobreturno) {
}
