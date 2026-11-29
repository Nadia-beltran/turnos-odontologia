package ar.turnos.consultorio;

/** El consultorio no está en el estado que exige el cambio pedido (suspender, reactivar): responde 409 (C-23 D2). */
public class TransicionConsultorioInvalidaException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public TransicionConsultorioInvalidaException(EstadoConsultorio actual, EstadoConsultorio destino) {
        super("El consultorio está " + actual + " y no puede pasar a " + destino + ".");
    }
}
