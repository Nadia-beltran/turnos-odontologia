package ar.turnos.pacientes;

import java.time.LocalDate;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Alta de paciente. El DNI se normaliza en el servicio (RN-PA-02). */
public record PacienteRequest(
        @NotBlank @Size(max = 20) String dni,
        @NotBlank @Size(max = 80) String nombre,
        @NotBlank @Size(max = 80) String apellido,
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(max = 30) String telefono,
        LocalDate fechaNacimiento) {
}
