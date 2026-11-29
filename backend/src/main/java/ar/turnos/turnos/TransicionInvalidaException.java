package ar.turnos.turnos;

/** El cambio de estado no está permitido por RN-TU-01 (o la asistencia se pidió antes del inicio). */
public class TransicionInvalidaException extends RuntimeException {

    public TransicionInvalidaException(TurnoEstado desde, String intento) {
        super("Un turno " + desde + " no admite: " + intento + ".");
    }
}
