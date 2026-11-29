package ar.turnos.listaespera;

/** El paciente ya tiene una inscripción {@code ACTIVA} en el consultorio (409 {@code /problems/inscripcion-activa}). */
class InscripcionActivaException extends RuntimeException {

    InscripcionActivaException() {
        super("Ya estás en la lista de espera de este consultorio.");
    }
}
