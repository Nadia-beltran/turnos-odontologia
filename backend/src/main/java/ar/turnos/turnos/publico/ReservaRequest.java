package ar.turnos.turnos.publico;

import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Reserva online (RN-RE-01): todos los datos son obligatorios. El consultorio sale del slug, nunca del cuerpo. */
public record ReservaRequest(@NotNull UUID prestacionId, @NotNull OffsetDateTime inicio, @NotBlank @Size(max = 80) String nombre,
        @NotBlank @Size(max = 80) String apellido, @NotBlank @Size(max = 20) String dni,
        @NotBlank @Email @Size(max = 254) String email, @NotBlank @Size(max = 30) String telefono) {
}
