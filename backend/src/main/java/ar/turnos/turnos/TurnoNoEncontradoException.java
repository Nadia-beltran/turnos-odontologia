package ar.turnos.turnos;

public class TurnoNoEncontradoException extends RuntimeException {

    public TurnoNoEncontradoException() {
        super("El turno no existe.");
    }
}
