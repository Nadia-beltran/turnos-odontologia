package ar.turnos.clinica;

/** El código no es una pieza FDI existente. El mensaje no incluye datos clínicos. */
public class PiezaFdiInvalidaException extends RuntimeException {

    public PiezaFdiInvalidaException(int codigo) {
        super("La pieza " + codigo + " no es un código FDI válido.");
    }
}
