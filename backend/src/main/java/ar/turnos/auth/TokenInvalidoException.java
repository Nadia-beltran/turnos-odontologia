package ar.turnos.auth;

/** Token inexistente, usado o vencido. {@code vencido} distingue el 'type' de la respuesta 400. */
public class TokenInvalidoException extends RuntimeException {

    private final boolean vencido;

    public TokenInvalidoException(boolean vencido) {
        super(vencido ? "Token vencido" : "Token inválido");
        this.vencido = vencido;
    }

    public boolean isVencido() {
        return vencido;
    }
}
