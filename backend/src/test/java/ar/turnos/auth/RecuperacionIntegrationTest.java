package ar.turnos.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/** Spec password-recovery (US-004, design D2 y D4). */
class RecuperacionIntegrationTest extends AbstractAuthIntegrationTest {

    private static final String NUEVA = "nueva-clave-ficticia";

    private ResultActions recuperar(String email) throws Exception {
        return mvc.perform(post("/api/auth/recuperar").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\"}"));
    }

    private ResultActions restablecer(String token, String password) throws Exception {
        return mvc.perform(post("/api/auth/restablecer").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + token + "\",\"password\":\"" + password + "\"}"));
    }

    private int notificaciones(String email) {
        return jdbc.queryForObject("select count(*) from notificacion where destinatario = ? and tipo = 'RECUPERACION_CONTRASENA'",
                Integer.class, email);
    }

    private String pedirToken(String email) throws Exception {
        recuperar(email).andExpect(status().isAccepted());
        return tokenEnviado(email, "RECUPERACION_CONTRASENA");
    }

    @Test
    void cuentaExistenteEncolaLaNotificacionEnSuConsultorio() throws Exception {
        String email = email();
        UUID consultorio = consultorio("ACTIVO");
        usuario(consultorio, email, Rol.ODONTOLOGO, true, true);

        recuperar(email.toUpperCase()).andExpect(status().isAccepted());

        assertThat(jdbc.queryForMap("select estado, consultorio_id from notificacion where destinatario = ? and tipo = 'RECUPERACION_CONTRASENA'",
                email)).containsEntry("estado", "PENDIENTE").containsEntry("consultorio_id", consultorio);
    }

    @Test
    void cuentaInexistenteInactivaOAdminRespondenIgualYNoEncolan() throws Exception {
        String existente = odontologo();
        String cuerpoBase = recuperar(existente).andReturn().getResponse().getContentAsString();
        String inactivo = email();
        usuario(consultorio("ACTIVO"), inactivo, Rol.ODONTOLOGO, true, false);
        String admin = email();
        usuario(null, admin, Rol.ADMIN_SAAS, true, true);

        for (String e : new String[] { "nadie@example.com", inactivo, admin }) {
            var r = recuperar(e).andExpect(status().isAccepted()).andReturn().getResponse();
            assertThat(r.getContentAsString()).isEqualTo(cuerpoBase);
            assertThat(notificaciones(e)).isZero();
        }
        assertThat(notificaciones(existente)).isEqualTo(1);
    }

    @Test
    void emailConFormatoInvalidoResponde400() throws Exception {
        recuperar("no-es-un-email").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(hasItem("email")));
    }

    @Test
    void restablecerCambiaLaContrasenaYElTokenNoSirveDeNuevo() throws Exception {
        String email = odontologo();
        String token = pedirToken(email);

        restablecer(token, NUEVA).andExpect(status().isOk());

        assertThat(login(email, NUEVA).getResponse().getStatus()).isEqualTo(200);
        assertThat(login(email, CLAVE).getResponse().getStatus()).isEqualTo(401);
        restablecer(token, "otra-clave-ficticia").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value(containsString("token-invalido")));
        assertThat(login(email, NUEVA).getResponse().getStatus()).isEqualTo(200);
        assertThat(jdbc.queryForObject("select count(*) from auditoria where accion = 'CONTRASENA_RESTABLECIDA' and entidad_id = (select id from usuario where email = ?)",
                Integer.class, email)).isEqualTo(1);
    }

    @Test
    void tokenVencidoDe61MinutosSeRechaza() throws Exception {
        String email = odontologo();
        String token = pedirToken(email);
        jdbc.update("update token_cuenta set expira_at = now() - interval '1 minute' where token_hash = ?",
                TokenCuentaService.hash(token));

        restablecer(token, NUEVA).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value(containsString("token-vencido")));

        assertThat(login(email, CLAVE).getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    void contrasenaCortaNoConsumeElToken() throws Exception {
        String email = odontologo();
        String token = pedirToken(email);

        restablecer(token, "123456789").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(hasItem("password")));

        restablecer(token, NUEVA).andExpect(status().isOk());
    }
}
