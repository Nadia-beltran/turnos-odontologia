package ar.turnos.turnos;

import java.time.LocalDateTime;

import jakarta.validation.constraints.NotNull;

/** Nuevo inicio en la hora local del consultorio. */
public record ReprogramarRequest(@NotNull LocalDateTime inicio) {
}
