package ar.turnos.auth;

import java.io.IOException;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import ar.turnos.shared.tenancy.TenantContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Ejecuta el resto de la cadena con el consultorio del usuario en sesión (RN-MT-01, RN-MT-02; design D7).
 * Sin sesión o con un {@code ADMIN_SAAS} (sin consultorio) no hay contexto y el filtro de Hibernate falla cerrado.
 */
public class TenantSesionFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof UsuarioSesion u && u.consultorioId() != null) {
            try {
                TenantContext.ejecutarCon(u.consultorioId(), () -> {
                    try {
                        chain.doFilter(request, response);
                    } catch (IOException | ServletException e) {
                        throw new EnvueltaException(e);
                    }
                });
            } catch (EnvueltaException e) {
                if (e.getCause() instanceof ServletException se) {
                    throw se;
                }
                throw (IOException) e.getCause();
            }
        } else {
            chain.doFilter(request, response);
        }
    }

    /** Lleva una excepción chequeada a través del bloque de {@code TenantContext}. */
    private static final class EnvueltaException extends RuntimeException {

        private static final long serialVersionUID = 1L;

        EnvueltaException(Exception causa) {
            super(causa);
        }
    }
}
