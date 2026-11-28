package ar.turnos.auth;

import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import ar.turnos.auditoria.AuditService;
import ar.turnos.notificaciones.NotificacionService;
import ar.turnos.notificaciones.TipoNotificacion;
import ar.turnos.shared.tenancy.TenantContext;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/** Recuperación de contraseña (US-004, design D2 y D4). */
@Service
public class RecuperacionService {

    private final CuentaPorEmail cuentas;
    private final TransactionTemplate tx;
    private final TokenCuentaService tokens;
    private final NotificacionService notificaciones;
    private final UsuarioRepository usuarios;
    private final PasswordEncoder encoder;
    private final AuditService auditoria;
    private final String baseUrl;

    @PersistenceContext
    private EntityManager em;

    RecuperacionService(CuentaPorEmail cuentas, TransactionTemplate tx, TokenCuentaService tokens,
            NotificacionService notificaciones, UsuarioRepository usuarios, PasswordEncoder encoder,
            AuditService auditoria, @Value("${app.base-url}") String baseUrl) {
        this.cuentas = cuentas;
        this.tx = tx;
        this.tokens = tokens;
        this.notificaciones = notificaciones;
        this.usuarios = usuarios;
        this.encoder = encoder;
        this.auditoria = auditoria;
        this.baseUrl = baseUrl;
    }

    /**
     * Si hay un usuario activo de un consultorio con ese email, emite el token y encola el email en su consultorio.
     * Si no, no hace nada: el llamador responde igual en ambos casos.
     */
    public void solicitar(String email) {
        tx.executeWithoutResult(status -> cuentas.conUsuario(email, opt -> {
            opt.filter(u -> u.isActivo() && u.getConsultorioId() != null).ifPresent(u -> {
                String token = tokens.emitir(u, TipoToken.RECUPERACION_CONTRASENA);
                // La notificación queda en el consultorio del usuario, no en modo sistema.
                TenantContext.ejecutarCon(u.getConsultorioId(), () -> notificaciones.encolar(
                        TipoNotificacion.RECUPERACION_CONTRASENA, u.getEmail(),
                        Map.of("nombre", u.getNombre(), "link", baseUrl + "/recuperar?token=" + token), null));
            });
            return null;
        }));
    }

    /** @throws TokenInvalidoException si el token no existe, ya se usó o venció */
    @Transactional
    public void restablecer(String token, String passwordNueva) {
        TokenConsumido consumido = tokens.consumir(token, TipoToken.RECUPERACION_CONTRASENA);
        TenantContext.ejecutarCon(consumido.consultorioId(), () -> {
            Usuario usuario = usuarios.findById(consumido.usuarioId()).orElseThrow();
            usuario.cambiarPassword(encoder.encode(passwordNueva));
            auditoria.registrar("CONTRASENA_RESTABLECIDA", "usuario", usuario.getId(), null);
            em.flush(); // las guardas de Usuario se evalúan con el contexto del consultorio todavía puesto
        });
    }
}
