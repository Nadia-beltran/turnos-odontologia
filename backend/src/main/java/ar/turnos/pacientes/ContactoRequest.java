package ar.turnos.pacientes;

import java.time.LocalDate;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Modificación de contacto: el DNI no se envía ni cambia. */
public record ContactoRequest(
        @NotBlank @Size(max = 80) String nombre,
        @NotBlank @Size(max = 80) String apellido,
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(max = 30) String telefono,
        LocalDate fechaNacimiento) {
}
