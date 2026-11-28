package ar.turnos.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import jakarta.servlet.http.Cookie;

/** Spec account-registration "Reenvío del link de verificación" (US-002), con sesión obtenida por un login real. */
class ReenvioVerificacionIntegrationTest extends AbstractAuthIntegrationTest {

    private int notificaciones(String email) {
        return jdbc.queryForObject("select count(*) from notificacion where destinatario = ? and tipo = 'VERIFICACION_EMAIL'",
                Integer.class, email);
    }

    @Test
    void conTokenVencidoElReenvioEncolaUnoNuevoYEseTokenActivaElConsultorio() throws Exception {
        String email = email();
        UUID consultorio = registrarPorApi(email);
        String viejo = tokenEnviado(email, "VERIFICACION_EMAIL");
        envejecerToken(viejo, 49, 48);
        Cookie sesion = sesion(login(email, CLAVE));
        assertThat(sesion).isNotNull();

        mvc.perform(post("/api/auth/verificar-email/reenviar").cookie(sesion).with(csrf())).andExpect(status().isAccepted());

        assertThat(notificaciones(email)).isEqualTo(2);
        String nuevo = tokenEnviado(email, "VERIFICACION_EMAIL");
        assertThat(nuevo).isNotEqualTo(viejo);
        mvc.perform(post("/api/auth/verificar-email").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + nuevo + "\"}")).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("select estado from consultorio where id = ?", String.class, consultorio))
                .isEqualTo("ACTIVO");
    }

    @Test
    void conElEmailYaVerificadoResponde409SinEncolar() throws Exception {
        String email = odontologo(); // creado con email verificado
        Cookie sesion = sesion(login(email, CLAVE));

        mvc.perform(post("/api/auth/verificar-email/reenviar").cookie(sesion).with(csrf())).andExpect(status().isConflict());

        assertThat(notificaciones(email)).isZero();
    }

    @Test
    void sinSesionResponde401SinEncolar() throws Exception {
        String email = email();
        registrarPorApi(email);

        mvc.perform(post("/api/auth/verificar-email/reenviar").with(csrf())).andExpect(status().isUnauthorized());

        assertThat(notificaciones(email)).isEqualTo(1); // solo la del alta
    }
}
