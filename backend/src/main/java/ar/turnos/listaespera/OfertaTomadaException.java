package ar.turnos.listaespera;

/** La oferta ya la tomó otra persona o se anuló (409 {@code /problems/oferta-tomada}). */
class OfertaTomadaException extends RuntimeException {

    OfertaTomadaException() {
        super("Ese turno ya fue tomado.");
    }
}
