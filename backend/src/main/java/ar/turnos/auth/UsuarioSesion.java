package ar.turnos.auth;

import java.io.Serializable;
import java.security.Principal;
import java.util.UUID;

/**
 * Principal guardado en la sesión (design D5): solo identificadores y datos mínimos. El resto se relee de la base.
 * Un cambio incompatible solo obliga a volver a iniciar sesión.
 */
public record UsuarioSesion(UUID usuarioId, UUID consultorioId, Rol rol, String email) implements Serializable, Principal {

    private static final long serialVersionUID = 1L;

    /** Nombre corto: Spring Session lo guarda en {@code PRINCIPAL_NAME VARCHAR(100)}. */
    @Override
    public String getName() {
        return usuarioId.toString();
    }
}
