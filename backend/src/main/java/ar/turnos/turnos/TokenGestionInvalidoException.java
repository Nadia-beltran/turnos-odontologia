package ar.turnos.turnos;

/** El token de gestión no se puede usar: no existe, fue revocado o ya venció. */
public class TokenGestionInvalidoException extends RuntimeException {

    public enum Motivo {
        INEXISTENTE, REVOCADO, VENCIDO
    }

    private final Motivo motivo;

    public TokenGestionInvalidoException(Motivo motivo) {
        super("Token de gestión inválido: " + motivo);
        this.motivo = motivo;
    }

    public Motivo getMotivo() {
        return motivo;
    }
}
