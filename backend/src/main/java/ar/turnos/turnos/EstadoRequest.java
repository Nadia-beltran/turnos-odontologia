package ar.turnos.turnos;

import jakarta.validation.constraints.NotNull;

/** {@code ATENDIDO} o {@code AUSENTE}; otro estado responde 400. */
public record EstadoRequest(@NotNull TurnoEstado estado) {
}
