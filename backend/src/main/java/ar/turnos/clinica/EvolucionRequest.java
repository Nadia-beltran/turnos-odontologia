package ar.turnos.clinica;

import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Sin consultorio ni autor ni fecha: los pone el servidor (RN-MT-02). */
public record EvolucionRequest(
        @NotBlank @Size(max = EvolucionService.MAX_TEXTO) String texto,
        UUID turnoId,
        UUID rectificaId) {
}
