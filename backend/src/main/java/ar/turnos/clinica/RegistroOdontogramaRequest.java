package ar.turnos.clinica;

import java.util.UUID;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Sin consultorio ni autor ni fecha: los pone el servidor (RN-MT-02). */
public record RegistroOdontogramaRequest(
        @NotNull Integer pieza,
        @NotNull CaraDental cara,
        @NotNull EstadoPieza estado,
        @NotNull SituacionPieza situacion,
        @Size(max = 500) String nota,
        UUID reemplazaId) {
}
