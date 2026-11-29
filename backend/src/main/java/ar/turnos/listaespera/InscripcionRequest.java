package ar.turnos.listaespera;

import java.time.LocalDate;
import java.util.UUID;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Inscripción pública (RN-LE-01). El consultorio sale del slug, nunca del cuerpo (RN-MT-02). */
public record InscripcionRequest(UUID prestacionId, @NotNull LocalDate fechaDesde, @NotNull LocalDate fechaHasta,
        @NotBlank @Size(max = 80) String nombre, @NotBlank @Size(max = 80) String apellido, @NotBlank @Size(max = 20) String dni,
        @NotBlank @Email @Size(max = 254) String email, @NotBlank @Size(max = 30) String telefono) {
}
