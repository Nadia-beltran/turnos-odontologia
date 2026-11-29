package ar.turnos.pacientes;

/** El DNI ingresado no tiene entre 7 y 9 dígitos (RN-PA-02). */
public class DniInvalidoException extends RuntimeException {

    public DniInvalidoException() {
        super("El DNI debe tener entre 7 y 9 dígitos.");
    }
}
