package ar.turnos.pacientes;

import java.time.LocalDate;
import java.util.UUID;

/** Datos de contacto de un paciente, solo para el consultorio. */
public record PacienteResponse(UUID id, String dni, String nombre, String apellido, String email, String telefono,
        LocalDate fechaNacimiento) {

    public static PacienteResponse de(Paciente p) {
        return new PacienteResponse(p.getId(), p.getDni(), p.getNombre(), p.getApellido(), p.getEmail(), p.getTelefono(),
                p.getFechaNacimiento());
    }
}
