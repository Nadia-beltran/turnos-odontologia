package ar.turnos.turnos;

public class PrestacionNoEncontradaException extends RuntimeException {

    public PrestacionNoEncontradaException() {
        super("La prestación no existe.");
    }
}
