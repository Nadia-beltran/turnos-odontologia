package ar.turnos.auth;

import org.springframework.context.annotation.Primary;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import ar.turnos.auditoria.ActorAuditoria;
import ar.turnos.auditoria.ActorAuditoriaProvider;
import ar.turnos.auditoria.ActorTipo;

/** Actor de auditoría desde la sesión (RN-SG-02). {@code @Primary}: convive con el bean por defecto de C-04. */
@Component
@Primary
public class ActorSesionProvider implements ActorAuditoriaProvider {

    @Override
    public ActorAuditoria actual() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof UsuarioSesion u) {
            return new ActorAuditoria(ActorTipo.USUARIO, u.usuarioId());
        }
        return ActorAuditoria.SISTEMA;
    }
}
