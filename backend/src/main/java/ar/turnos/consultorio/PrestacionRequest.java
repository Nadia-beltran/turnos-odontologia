package ar.turnos.consultorio;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Alta y edición de una prestación. En el alta {@code activa} se ignora; en la edición, nulo conserva el estado. */
public record PrestacionRequest(
        @NotBlank @Size(max = 80) String nombre,
        @NotNull @Min(5) @Max(480) @MultiploDeCinco Integer duracionMin,
        @NotNull Boolean reservableOnline,
        Boolean activa) {
}
