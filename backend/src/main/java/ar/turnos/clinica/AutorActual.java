package ar.turnos.clinica;

import java.util.UUID;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import ar.turnos.auth.UsuarioSesion;

/** El autor de un registro clínico sale siempre de la sesión, nunca del cuerpo de la request. */
final class AutorActual {

    private AutorActual() {
    }

    static UUID usuarioId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof UsuarioSesion u) {
            return u.usuarioId();
        }
        throw new IllegalStateException("La ficha clínica solo se escribe con una sesión de usuario");
    }
}
