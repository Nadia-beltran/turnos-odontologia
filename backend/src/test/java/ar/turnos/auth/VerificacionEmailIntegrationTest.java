package ar.turnos.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/** Spec account-registration "Verificación del email" (RN-AU-02, design D4 y D10). */
class VerificacionEmailIntegrationTest extends AbstractAuthIntegrationTest {

    private ResultActions verificar(String token) throws Exception {
        return mvc.perform(post("/api/auth/verificar-email").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + token + "\"}"));
    }

    private String estado(UUID consultorio) {
        return jdbc.queryForObject("select estado from consultorio where id = ?", String.class, consultorio);
    }

    @Test
    void tokenVigenteActivaElConsultorio() throws Exception {
        String email = email();
        UUID consultorio = registrarPorApi(email);
        String token = tokenEnviado(email, "VERIFICACION_EMAIL");
        envejecerToken(token, 1, 48); // emitido hace 1 h

        verificar(token).andExpect(status().isOk());

        assertThat(jdbc.queryForObject("select email_verificado from usuario where email = ?", Boolean.class, email)).isTrue();
        assertThat(estado(consultorio)).isEqualTo("ACTIVO");
    }

    @Test
    void tokenVencidoDe49HorasSeRechazaConSuType() throws Exception {
        String email = email();
        UUID consultorio = registrarPorApi(email);
        String token = tokenEnviado(email, "VERIFICACION_EMAIL");
        envejecerToken(token, 49, 48);

        verificar(token).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value(containsString("token-vencido")));

        assertThat(estado(consultorio)).isEqualTo("PENDIENTE_VERIFICACION");
    }

    @Test
    void tokenReutilizadoOInexistenteSeRechaza() throws Exception {
        String email = email();
        registrarPorApi(email);
        String token = tokenEnviado(email, "VERIFICACION_EMAIL");
        verificar(token).andExpect(status().isOk());

        verificar(token).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value(containsString("token-invalido")));
        verificar("nunca-emitido").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value(containsString("token-invalido")));
    }

    @Test
    void unConsultorioSuspendidoSigueSuspendido() throws Exception {
        String email = email();
        UUID consultorio = registrarPorApi(email);
        jdbc.update("update consultorio set estado = 'SUSPENDIDO' where id = ?", consultorio);

        verificar(tokenEnviado(email, "VERIFICACION_EMAIL")).andExpect(status().isOk());

        assertThat(jdbc.queryForObject("select email_verificado from usuario where email = ?", Boolean.class, email)).isTrue();
        assertThat(estado(consultorio)).isEqualTo("SUSPENDIDO");
    }

    @Test
    void laAuditoriaNoLlevaEmailNiToken() throws Exception {
        String email = email();
        UUID consultorio = registrarPorApi(email);
        String token = tokenEnviado(email, "VERIFICACION_EMAIL");

        verificar(token).andExpect(status().isOk());

        List<String> filas = jdbc.queryForList(
                "select accion || ' ' || coalesce(datos::text, '') from auditoria where consultorio_id = ? order by id",
                String.class, consultorio);
        assertThat(filas).hasSize(2);
        assertThat(filas.get(0)).startsWith("CONSULTORIO_REGISTRADO");
        assertThat(filas.get(1)).startsWith("EMAIL_VERIFICADO");
        assertThat(String.join(" ", filas)).doesNotContain(email).doesNotContain(token);
    }
}
