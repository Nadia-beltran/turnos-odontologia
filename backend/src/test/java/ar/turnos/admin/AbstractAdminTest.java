package ar.turnos.admin;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import ar.turnos.auth.Rol;
import ar.turnos.auth.UsuarioSesion;
import ar.turnos.consultorio.AbstractConfiguracionApiTest;
import ar.turnos.turnos.TurnosTestConfig;
import ar.turnos.turnos.TurnosTestConfig.RelojDePrueba;

/** Base de los tests HTTP de C-23: un {@code ADMIN_SAAS} ficticio con sesión simulada y el reloj fijable. Solo datos ficticios. */
@Import(TurnosTestConfig.class)
abstract class AbstractAdminTest extends AbstractConfiguracionApiTest {

    static final String IP_ADMIN = "192.0.2.20";

    @Autowired
    protected RelojDePrueba reloj;

    protected UsuarioSesion admin;

    @BeforeEach
    void crearAdmin() {
        reloj.liberar();
        String email = "admin." + UUID.randomUUID().toString().substring(0, 8) + "@ejemplo.test";
        admin = new UsuarioSesion(usuario(null, email, Rol.ADMIN_SAAS, true, true), null, Rol.ADMIN_SAAS, email);
    }

    @AfterEach
    void liberarReloj() {
        reloj.liberar();
    }

    /** Consultorio ficticio sin datos de pacientes, con el estado y el plan dados. */
    protected UUID consultorio(String estado, String plan) {
        UUID id = consultorio(estado);
        jdbc.update("update consultorio set plan = ? where id = ?", plan, id);
        return id;
    }

    protected static RequestPostProcessor desde(String ip) {
        return request -> {
            request.setRemoteAddr(ip);
            return request;
        };
    }

    protected ResultActions patchComo(UsuarioSesion u, UUID id, String cuerpo) throws Exception {
        return mvc.perform(patch("/api/admin/consultorios/" + id).with(como(u)).with(desde(IP_ADMIN))
                .contentType(MediaType.APPLICATION_JSON).content(cuerpo));
    }

    protected ResultActions cambiar(UUID id, String cuerpo) throws Exception {
        return patchComo(admin, id, cuerpo);
    }

    protected ResultActions pedir(String ruta) throws Exception {
        return mvc.perform(get(ruta).with(como(admin)));
    }

    protected String estadoDe(UUID id) {
        return jdbc.queryForObject("select estado from consultorio where id = ?", String.class, id);
    }

    protected String planDe(UUID id) {
        return jdbc.queryForObject("select plan from consultorio where id = ?", String.class, id);
    }

    protected List<String> acciones(UUID consultorio) {
        return jdbc.queryForList("select accion from auditoria where entidad = 'consultorio' and entidad_id = ? order by id",
                String.class, consultorio);
    }
}
