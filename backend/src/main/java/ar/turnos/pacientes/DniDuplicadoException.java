package ar.turnos.pacientes;

/** Ya existe un paciente con ese DNI en el consultorio (RN-PA-01). */
public class DniDuplicadoException extends RuntimeException {

    public DniDuplicadoException() {
        super("Ya existe un paciente con ese DNI en el consultorio.");
    }
}
