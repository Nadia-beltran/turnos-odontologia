package ar.turnos.auth;

import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import ar.turnos.auditoria.AuditService;
import ar.turnos.consultorio.Consultorio;
import ar.turnos.consultorio.ConsultorioRepository;
import ar.turnos.consultorio.EstadoConsultorio;
import ar.turnos.notificaciones.NotificacionService;
import ar.turnos.notificaciones.TipoNotificacion;
import ar.turnos.shared.tenancy.TenantContext;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/** Verificación del email y reenvío del link (US-002, RN-AU-02; design D4, D5 y D10). */
@Service
public class VerificacionService {

    private final TokenCuentaService tokens;
    private final UsuarioRepository usuarios;
    private final ConsultorioRepository consultorios;
    private final AuditService auditoria;
    private final NotificacionService notificaciones;
    private final String baseUrl;

    @PersistenceContext
    private EntityManager em;

    VerificacionService(TokenCuentaService tokens, UsuarioRepository usuarios, ConsultorioRepository consultorios,
            AuditService auditoria, NotificacionService notificaciones, @Value("${app.base-url}") String baseUrl) {
        this.tokens = tokens;
        this.usuarios = usuarios;
        this.consultorios = consultorios;
        this.auditoria = auditoria;
        this.notificaciones = notificaciones;
        this.baseUrl = baseUrl;
    }

    /**
     * Marca el email como verificado y activa el consultorio si estaba pendiente. Un consultorio suspendido sigue
     * suspendido. Todo en una transacción: si algo falla, el token no queda consumido.
     */
    @Transactional
    public void verificar(String token) {
        TokenConsumido consumido = tokens.consumir(token, TipoToken.VERIFICACION_EMAIL);
        TenantContext.ejecutarCon(consumido.consultorioId(), () -> {
            Usuario usuario = usuarios.findById(consumido.usuarioId()).orElseThrow();
            usuario.verificarEmail();
            Consultorio consultorio = consultorios.findById(consumido.consultorioId()).orElseThrow();
            if (consultorio.getEstado() == EstadoConsultorio.PENDIENTE_VERIFICACION) {
                consultorio.activar();
                auditoria.registrar("CONSULTORIO_REGISTRADO", "consultorio", consultorio.getId(),
                        Map.of("estado", consultorio.getEstado().name()));
            }
            auditoria.registrar("EMAIL_VERIFICADO", "usuario", usuario.getId(), Map.of("rol", usuario.getRol().name()));
            em.flush(); // las guardas de Usuario se evalúan con el contexto del consultorio todavía puesto
        });
    }

    /** Con sesión de ODONTOLOGO: el consultorio sale del contexto que puso la sesión (design D5). */
    @Transactional
    public void reenviar(UsuarioSesion sesion) {
        Usuario usuario = usuarios.findById(sesion.usuarioId()).orElseThrow();
        if (usuario.isEmailVerificado()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "El email ya está verificado.");
        }
        String token = tokens.emitir(usuario, TipoToken.VERIFICACION_EMAIL);
        notificaciones.encolar(TipoNotificacion.VERIFICACION_EMAIL, usuario.getEmail(),
                Map.of("nombre", usuario.getNombre(), "link", baseUrl + "/verificar-email?token=" + token), null);
    }
}
