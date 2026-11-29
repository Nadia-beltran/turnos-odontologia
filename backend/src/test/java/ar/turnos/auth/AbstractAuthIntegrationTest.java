package ar.turnos.auth;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import ar.turnos.shared.AbstractIntegrationTest;
import jakarta.servlet.http.Cookie;

/**
 * Base de los tests HTTP de autenticación: MockMvc con la cadena de seguridad real, PostgreSQL real y datos ficticios
 * ({@code @example.com}). Sube el límite de tasa para que los tests no se bloqueen entre sí por compartir la IP.
 */
@AutoConfigureMockMvc
@TestPropertySource(properties = "app.auth.limite-tasa.capacidad=100000")
public abstract class AbstractAuthIntegrationTest extends AbstractIntegrationTest {

    static final String CLAVE = "clave-ficticia-123";

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected JdbcTemplate jdbc;

    @Autowired
    protected PasswordEncoder encoder;

    protected UUID consultorio(String estado) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into consultorio (id, nombre, slug, email_contacto, estado) values (?, 'Consultorio de prueba', ?, 'contacto@example.com', ?)",
                id, "auth-" + id.toString().substring(0, 8), estado);
        return id;
    }

    protected String email() {
        return "usuario." + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
    }

    protected UUID usuario(UUID consultorio, String email, Rol rol, boolean verificado, boolean activo) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into usuario (id, consultorio_id, email, password_hash, nombre, rol, email_verificado, activo) values (?, ?, ?, ?, 'Ana Ficticia', ?, ?, ?)",
                id, consultorio, email, encoder.encode(CLAVE), rol.name(), verificado, activo);
        return id;
    }

    /** Odontólogo activo de un consultorio ACTIVO, con email verificado. */
    protected String odontologo() {
        String email = email();
        usuario(consultorio("ACTIVO"), email, Rol.ODONTOLOGO, true, true);
        return email;
    }

    protected MvcResult login(String email, String password, Cookie... cookies) throws Exception {
        var req = post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}");
        if (cookies.length > 0) {
            req.cookie(cookies);
        }
        return mvc.perform(req).andReturn();
    }

    /** Registra un consultorio por la API (contraseña {@link #CLAVE}) y devuelve el id del consultorio. */
    protected UUID registrarPorApi(String email) throws Exception {
        mvc.perform(post("/api/auth/registro").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombreConsultorio\":\"Consultorio Prueba\",\"nombre\":\"Ana Ficticia\",\"email\":\"" + email
                        + "\",\"password\":\"" + CLAVE + "\"}"));
        return jdbc.queryForObject("select consultorio_id from usuario where email = ?", UUID.class, email);
    }

    /** El token en claro solo existe en el link del outbox: se lee de la última notificación del tipo dado. */
    protected String tokenEnviado(String email, String tipo) {
        String link = jdbc.queryForObject("select payload->>'link' from notificacion where destinatario = ? and tipo = ? "
                + "order by created_at desc, id desc limit 1", String.class, email, tipo);
        return link.substring(link.indexOf("token=") + "token=".length());
    }

    /** Hace que el token haya sido emitido hace {@code horas}: ajusta su vencimiento según el tipo. */
    protected void envejecerToken(String token, long horas, long venceEnHoras) {
        jdbc.update("update token_cuenta set expira_at = now() - make_interval(hours => ?) + make_interval(hours => ?) where token_hash = ?",
                (int) horas, (int) venceEnHoras, ar.turnos.auth.TokenCuentaService.hash(token));
    }

    protected Cookie sesion(MvcResult login) {
        return login.getResponse().getCookie("SESSION");
    }
}
