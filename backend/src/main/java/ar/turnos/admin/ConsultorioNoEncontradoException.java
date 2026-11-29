package ar.turnos.admin;

class ConsultorioNoEncontradoException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    ConsultorioNoEncontradoException() {
        super("No existe el consultorio.");
    }
}
