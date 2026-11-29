package ar.turnos.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import ar.turnos.shared.AbstractIntegrationTest;

/** Spec user-session "Límite de tasa en autenticación", con un límite de prueba de 3 por minuto. */
@AutoConfigureMockMvc
@TestPropertySource(properties = { "app.auth.limite-tasa.capacidad=3", "app.auth.limite-tasa.ventana=PT1M" })
class LimiteTasaIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    private int login(String ip, String email) throws Exception {
        RequestPostProcessor desde = r -> {
            r.setRemoteAddr(ip);
            return r;
        };
        return mvc.perform(post("/api/auth/login").with(desde).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"incorrecta-123\"}"))
                .andReturn().getResponse().getStatus();
    }

    @Test
    void elCuartoPedidoDeLaMismaIpResponde429SinSumarIntentos() throws Exception {
        String email = "limite." + java.util.UUID.randomUUID().toString().substring(0, 8) + "@example.com";
        java.util.UUID consultorio = java.util.UUID.randomUUID();
        jdbc.update("insert into consultorio (id, nombre, slug, email_contacto, estado) values (?, 'Consultorio de prueba', ?, 'contacto@example.com', 'ACTIVO')",
                consultorio, "lim-" + consultorio.toString().substring(0, 8));
        jdbc.update("insert into usuario (id, consultorio_id, email, password_hash, nombre, rol) values (?, ?, ?, 'x', 'Ana Ficticia', 'ODONTOLOGO')",
                java.util.UUID.randomUUID(), consultorio, email);
        for (int i = 0; i < 3; i++) {
            assertThat(login("192.0.2.30", email)).isEqualTo(401);
        }
        String sql = "select intentos_fallidos from usuario where email = ?";
        assertThat(jdbc.queryForObject(sql, Integer.class, email)).isEqualTo(3);

        assertThat(login("192.0.2.30", email)).isEqualTo(429);

        assertThat(jdbc.queryForObject(sql, Integer.class, email)).isEqualTo(3);
    }

    @Test
    void otraIpNoSeVeAfectada() throws Exception {
        for (int i = 0; i < 4; i++) {
            login("192.0.2.10", "nadie@example.com");
        }
        assertThat(login("192.0.2.10", "nadie@example.com")).isEqualTo(429);
        assertThat(login("192.0.2.20", "nadie@example.com")).isNotEqualTo(429);
    }

    /** El guard del panel consulta me en cada navegación: no consume el cupo de las rutas que reciben credenciales. */
    @Test
    void consultarLaSesionNoConsumeElCupo() throws Exception {
        for (int i = 0; i < 5; i++) {
            int status = mvc.perform(get("/api/auth/me").with(r -> {
                r.setRemoteAddr("192.0.2.40");
                return r;
            })).andReturn().getResponse().getStatus();
            assertThat(status).isEqualTo(401);
        }
        assertThat(login("192.0.2.40", "nadie@example.com")).isNotEqualTo(429);
    }
}
