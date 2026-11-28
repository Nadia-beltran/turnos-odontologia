package ar.turnos.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import jakarta.servlet.http.Cookie;

/** Spec user-session: login, cookie, /me, logout, CSRF, rutas cerradas y rol (design D5). */
class LoginIntegrationTest extends AbstractAuthIntegrationTest {

    @Test
    void loginExitosoConEmailEnMayusculas() throws Exception {
        String email = email();
        var consultorio = consultorio("PENDIENTE_VERIFICACION");
        usuario(consultorio, email, Rol.ODONTOLOGO, false, true);

        mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\" " + email.toUpperCase() + " \",\"password\":\"" + CLAVE + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.rol").value("ODONTOLOGO"))
                .andExpect(jsonPath("$.nombre").value("Ana Ficticia"))
                .andExpect(jsonPath("$.emailVerificado").value(false)) // login sin verificar: la sesión se abre igual
                .andExpect(jsonPath("$.consultorio.id").value(consultorio.toString()))
                .andExpect(jsonPath("$.consultorio.estado").value("PENDIENTE_VERIFICACION"))
                .andExpect(jsonPath("$.consultorio.slug").exists());

        assertThat(jdbc.queryForObject("select ultimo_login_at is not null from usuario where email = ?", Boolean.class, email))
                .isTrue();
    }

    @Test
    void elIdDeSesionCambiaAlIniciarSesion() throws Exception {
        String email = odontologo();
        Cookie primera = sesion(login(email, CLAVE));

        Cookie segunda = sesion(login(email, CLAVE, primera));

        assertThat(segunda.getValue()).isNotEqualTo(primera.getValue());
        mvc.perform(get("/api/auth/me").cookie(primera)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").cookie(segunda)).andExpect(status().isOk());
    }

    @Test
    void credencialesInvalidasResponden401SinSesion() throws Exception {
        String email = odontologo();
        String inactivo = email();
        usuario(consultorio("ACTIVO"), inactivo, Rol.ODONTOLOGO, true, false);

        for (String[] c : new String[][] { { email, "incorrecta-123" }, { "nadie@example.com", CLAVE },
                { inactivo, CLAVE } }) {
            MvcResult r = login(c[0], c[1]);
            assertThat(r.getResponse().getStatus()).isEqualTo(401);
            assertThat(r.getResponse().getContentType()).startsWith(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            assertThat(sesion(r)).isNull();
        }
    }

    @Test
    void meConYSinSesion() throws Exception {
        String email = odontologo();
        Cookie sesion = sesion(login(email, CLAVE));

        mvc.perform(get("/api/auth/me").cookie(sesion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email));
        mvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void elAdminSaasTieneMeSinConsultorio() throws Exception {
        String email = email();
        usuario(null, email, Rol.ADMIN_SAAS, true, true);

        Cookie sesion = sesion(login(email, CLAVE));

        mvc.perform(get("/api/auth/me").cookie(sesion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rol").value("ADMIN_SAAS"))
                .andExpect(jsonPath("$.consultorio").doesNotExist());
    }

    @Test
    void logoutInvalidaLaSesion() throws Exception {
        Cookie sesion = sesion(login(odontologo(), CLAVE));

        mvc.perform(post("/api/auth/logout").cookie(sesion).with(csrf())).andExpect(status().isNoContent());

        mvc.perform(get("/api/auth/me").cookie(sesion)).andExpect(status().isUnauthorized());
    }

    @Test
    void loginSinTokenCsrfResponde403() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + odontologo() + "\",\"password\":\"" + CLAVE + "\"}"))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void unaRutaNoAbiertaSinSesionResponde401() throws Exception {
        mvc.perform(get("/api/ruta-que-no-existe"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void unRolNoPermitidoResponde403() throws Exception {
        String email = email();
        usuario(consultorio("ACTIVO"), email, Rol.RECEPCION, true, true);
        Cookie sesion = sesion(login(email, CLAVE));

        mvc.perform(get("/api/prueba/solo-odontologo").cookie(sesion))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }
}
