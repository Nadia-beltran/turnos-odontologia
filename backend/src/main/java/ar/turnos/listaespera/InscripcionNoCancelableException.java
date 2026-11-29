package ar.turnos.listaespera;

/** Baja desde el panel de una inscripción {@code ASIGNADA} o {@code VENCIDA} (409). */
class InscripcionNoCancelableException extends RuntimeException {

    InscripcionNoCancelableException() {
        super("La inscripción ya no está activa.");
    }
}
