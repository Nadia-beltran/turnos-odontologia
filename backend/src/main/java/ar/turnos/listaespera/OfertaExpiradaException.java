package ar.turnos.listaespera;

/** La oferta venció o la inscripción ya no está activa (410 {@code /problems/oferta-expirada}). */
class OfertaExpiradaException extends RuntimeException {

    OfertaExpiradaException() {
        super("Esta oferta ya no está disponible.");
    }
}
