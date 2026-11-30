package ar.turnos.turnos.gestion;

import java.time.OffsetDateTime;

import jakarta.validation.constraints.NotNull;

public record ReprogramarTokenRequest(@NotNull OffsetDateTime nuevoInicio) {
}
