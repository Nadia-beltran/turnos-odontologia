package ar.turnos.pacientes;

/** El paciente no existe o es de otro consultorio. */
public class PacienteNoEncontradoException extends RuntimeException {

    public PacienteNoEncontradoException() {
        super("El paciente no existe.");
    }
}
