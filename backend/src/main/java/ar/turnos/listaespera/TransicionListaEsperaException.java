package ar.turnos.listaespera;

/** Transición de estado no permitida en una inscripción u oferta (RN-LE-04). */
public class TransicionListaEsperaException extends RuntimeException {

    TransicionListaEsperaException(String entidad, Enum<?> estado, String intento) {
        super("No se puede " + intento + " " + entidad + " en estado " + estado);
    }
}
