package ar.turnos.turnos;

import java.util.UUID;

/** El token de gestión no se puede usar: no existe, fue revocado o ya venció. */
public class TokenGestionInvalidoException extends RuntimeException {

    public enum Motivo {
        INEXISTENTE, REVOCADO, VENCIDO
    }

    private final Motivo motivo;
    private final UUID consultorioId;

    public TokenGestionInvalidoException(Motivo motivo) {
        this(motivo, null);
    }

    /** @param consultorioId el del token si se lo conoce (revocado o vencido); {@code null} si es inexistente */
    public TokenGestionInvalidoException(Motivo motivo, UUID consultorioId) {
        super("Token de gestión inválido: " + motivo);
        this.motivo = motivo;
        this.consultorioId = consultorioId;
    }

    public Motivo getMotivo() {
        return motivo;
    }

    public UUID getConsultorioId() {
        return consultorioId;
    }
}
