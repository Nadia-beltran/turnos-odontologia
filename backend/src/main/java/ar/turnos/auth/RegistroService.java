package ar.turnos.auth;

import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import ar.turnos.consultorio.Consultorio;
import ar.turnos.consultorio.ConsultorioRegistrado;
import ar.turnos.consultorio.ConsultorioRepository;
import ar.turnos.consultorio.EstadoConsultorio;
import ar.turnos.consultorio.Sillon;
import ar.turnos.consultorio.SillonRepository;
import ar.turnos.notificaciones.NotificacionService;
import ar.turnos.notificaciones.TipoNotificacion;
import ar.turnos.shared.tenancy.TenantContext;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/**
 * Alta transaccional del consultorio con su odontólogo (RN-AU-01, design D6). No consulta si el email existe: intenta el
 * alta y traduce la violación del UNIQUE fuera de la transacción, porque en PostgreSQL una transacción con error queda
 * abortada y no se puede reutilizar.
 */
@Service
public class RegistroService {

    private static final String UNIQUE_EMAIL = "usuario_email_key";
    private static final String UNIQUE_SLUG = "consultorio_slug_key";

    private final TransactionTemplate tx;
    private final ConsultorioRepository consultorios;
    private final UsuarioRepository usuarios;
    private final SillonRepository sillones;
    private final TokenCuentaService tokens;
    private final NotificacionService notificaciones;
    private final PasswordEncoder encoder;
    private final ApplicationEventPublisher eventos;
    private final String baseUrl;

    @PersistenceContext
    private EntityManager em;

    RegistroService(TransactionTemplate tx, ConsultorioRepository consultorios, UsuarioRepository usuarios,
            SillonRepository sillones, TokenCuentaService tokens, NotificacionService notificaciones,
            PasswordEncoder encoder, ApplicationEventPublisher eventos, @Value("${app.base-url}") String baseUrl) {
        this.tx = tx;
        this.consultorios = consultorios;
        this.usuarios = usuarios;
        this.sillones = sillones;
        this.tokens = tokens;
        this.notificaciones = notificaciones;
        this.encoder = encoder;
        this.eventos = eventos;
        this.baseUrl = baseUrl;
    }

    /** Un email ya registrado no produce error ni datos: el llamador responde igual que en un alta nueva. */
    public void registrar(RegistroRequest req) {
        for (int intento = 0;; intento++) {
            try {
                tx.executeWithoutResult(status -> alta(req));
                return;
            } catch (RuntimeException e) { // Hibernate (flush directo) o Spring: se distingue por el nombre del UNIQUE
                String causa = String.valueOf(NestedExceptionUtils.getMostSpecificCause(e).getMessage());
                if (causa.contains(UNIQUE_EMAIL)) {
                    return;
                }
                if (!causa.contains(UNIQUE_SLUG) || intento > 0) {
                    throw e;
                }
                // Dos altas simultáneas tomaron el mismo slug: se reintenta una vez en una transacción nueva.
            }
        }
    }

    private void alta(RegistroRequest req) {
        String email = CuentaPorEmail.normalizar(req.email());
        Consultorio consultorio = consultorios.save(new Consultorio(req.nombreConsultorio().strip(), slugLibre(req),
                email, EstadoConsultorio.PENDIENTE_VERIFICACION));
        TenantContext.ejecutarCon(consultorio.getId(), () -> {
            Usuario odontologo = usuarios.save(new Usuario(consultorio.getId(), email,
                    encoder.encode(req.password()), req.nombre().strip(), Rol.ODONTOLOGO));
            sillones.save(new Sillon("Sillón 1"));
            String token = tokens.emitir(odontologo, TipoToken.VERIFICACION_EMAIL);
            notificaciones.encolar(TipoNotificacion.VERIFICACION_EMAIL, email,
                    Map.of("nombre", odontologo.getNombre(), "link", baseUrl + "/verificar-email?token=" + token), null);
            eventos.publishEvent(new ConsultorioRegistrado(consultorio.getId()));
        });
        em.flush(); // saca a la luz aquí las violaciones de UNIQUE
    }

    private String slugLibre(RegistroRequest req) {
        String slug = Slugs.desde(req.nombreConsultorio());
        return consultorios.existsBySlug(slug) ? Slugs.conSufijo(slug) : slug;
    }
}
