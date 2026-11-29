package ar.turnos.consultorio;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import java.util.List;
import java.util.UUID;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import ar.turnos.auth.AbstractAuthIntegrationTest;
import ar.turnos.auth.Rol;
import ar.turnos.auth.UsuarioSesion;

/**
 * Base de los tests HTTP de configuración (C-08, design D10): cada consultorio nace por la API de registro, así que trae
 * el seed real (prestaciones sugeridas y horario por defecto), y sus usuarios entran con una sesión simulada.
 */
public abstract class AbstractConfiguracionApiTest extends AbstractAuthIntegrationTest {

    protected record Clinica(UUID id, String email, UsuarioSesion odontologo, UsuarioSesion recepcion) {
    }

    protected Clinica nuevoConsultorio() throws Exception {
        String email = email();
        UUID id = registrarPorApi(email);
        UUID odontologoId = jdbc.queryForObject("select id from usuario where email = ?", UUID.class, email);
        String emailRecepcion = email();
        UUID recepcionId = usuario(id, emailRecepcion, Rol.RECEPCION, true, true);
        return new Clinica(id, email, new UsuarioSesion(odontologoId, id, Rol.ODONTOLOGO, email),
                new UsuarioSesion(recepcionId, id, Rol.RECEPCION, emailRecepcion));
    }

    /** Sesión simulada con CSRF: sirve para GET y para escrituras. */
    protected static RequestPostProcessor como(UsuarioSesion u) {
        var token = UsernamePasswordAuthenticationToken.authenticated(u, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + u.rol().name())));
        return request -> csrf().postProcessRequest(authentication(token).postProcessRequest(request));
    }

    protected int contar(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }
}
