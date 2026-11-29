package ar.turnos.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/** Spec saas-administration: acceso, listado, plan, suspensión, reactivación, errores y no-op (C-23). */
class AdminApiIntegrationTest extends AbstractAdminTest {

    @Test
    void sinSesionEs401() throws Exception {
        mvc.perform(get("/api/admin/metricas")).andExpect(status().isUnauthorized());
    }

    @Test
    void odontologoYRecepcionReciben403YElConsultorioNoCambia() throws Exception {
        Clinica c = nuevoConsultorio();
        jdbc.update("update consultorio set estado = 'ACTIVO' where id = ?", c.id());

        for (var u : List.of(c.odontologo(), c.recepcion())) {
            mvc.perform(get("/api/admin/consultorios").with(como(u))).andExpect(status().isForbidden());
            mvc.perform(get("/api/admin/metricas").with(como(u))).andExpect(status().isForbidden());
            patchComo(u, c.id(), "{\"estado\":\"SUSPENDIDO\"}").andExpect(status().isForbidden());
        }
        assertThat(estadoDe(c.id())).isEqualTo("ACTIVO");
    }

    @Test
    void patchSinTokenCsrfEs403() throws Exception {
        UUID id = consultorio("ACTIVO", "GRATUITO");
        var token = UsernamePasswordAuthenticationToken.authenticated(admin, null,
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN_SAAS")));

        mvc.perform(patch("/api/admin/consultorios/" + id).with(authentication(token))
                .contentType(MediaType.APPLICATION_JSON).content("{\"estado\":\"SUSPENDIDO\"}"))
                .andExpect(status().isForbidden());

        assertThat(estadoDe(id)).isEqualTo("ACTIVO");
    }

    @Test
    void listaTodosLosEstadosDelMasNuevoAlMasViejoConSoloSusCamposPublicos() throws Exception {
        UUID a = consultorio("ACTIVO", "GRATUITO");
        UUID b = consultorio("PENDIENTE_VERIFICACION", "GRATUITO");
        UUID c = consultorio("SUSPENDIDO", "PAGO");
        jdbc.update("update consultorio set created_at = now() + interval '1 day' where id = ?", a);
        jdbc.update("update consultorio set created_at = now() + interval '2 days' where id = ?", b);
        jdbc.update("update consultorio set created_at = now() + interval '3 days' where id = ?", c);

        pedir("/api/admin/consultorios").andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(c.toString())).andExpect(jsonPath("$[0].estado").value("SUSPENDIDO"))
                .andExpect(jsonPath("$[0].plan").value("PAGO"))
                .andExpect(jsonPath("$[1].id").value(b.toString())).andExpect(jsonPath("$[1].estado").value("PENDIENTE_VERIFICACION"))
                .andExpect(jsonPath("$[2].id").value(a.toString()))
                .andExpect(jsonPath("$[0].*", org.hamcrest.Matchers.hasSize(7)));
    }

    @Test
    void cambiaElPlan() throws Exception {
        UUID id = consultorio("ACTIVO", "GRATUITO");

        cambiar(id, "{\"plan\":\"PAGO\"}").andExpect(status().isOk()).andExpect(jsonPath("$.plan").value("PAGO"))
                .andExpect(jsonPath("$.estado").value("ACTIVO"));

        assertThat(planDe(id)).isEqualTo("PAGO");
    }

    @Test
    void suspendeYReactiva() throws Exception {
        UUID id = consultorio("ACTIVO", "GRATUITO");

        cambiar(id, "{\"estado\":\"SUSPENDIDO\"}").andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("SUSPENDIDO"));
        assertThat(estadoDe(id)).isEqualTo("SUSPENDIDO");

        cambiar(id, "{\"estado\":\"ACTIVO\"}").andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("ACTIVO"));
        assertThat(estadoDe(id)).isEqualTo("ACTIVO");
    }

    @Test
    void rechazaPlanInexistenteEstadoNoAdministrableYCuerpoVacioConElConsultorioIntacto() throws Exception {
        UUID id = consultorio("ACTIVO", "GRATUITO");

        cambiar(id, "{\"plan\":\"PREMIUM\"}").andExpect(status().isBadRequest());
        cambiar(id, "{\"estado\":\"PENDIENTE_VERIFICACION\"}").andExpect(status().isBadRequest());
        cambiar(id, "{}").andExpect(status().isBadRequest());

        assertThat(estadoDe(id)).isEqualTo("ACTIVO");
        assertThat(planDe(id)).isEqualTo("GRATUITO");
    }

    @Test
    void consultorioInexistenteEs404() throws Exception {
        cambiar(UUID.randomUUID(), "{\"plan\":\"PAGO\"}").andExpect(status().isNotFound());
    }

    @Test
    void unaTransicionInvalidaEs409YLaRequestCombinadaNoDejaCambiosParciales() throws Exception {
        UUID pendiente = consultorio("PENDIENTE_VERIFICACION", "GRATUITO");

        cambiar(pendiente, "{\"estado\":\"SUSPENDIDO\"}").andExpect(status().isConflict());
        cambiar(pendiente, "{\"estado\":\"ACTIVO\"}").andExpect(status().isConflict());
        cambiar(pendiente, "{\"plan\":\"PAGO\",\"estado\":\"SUSPENDIDO\"}").andExpect(status().isConflict());

        assertThat(estadoDe(pendiente)).isEqualTo("PENDIENTE_VERIFICACION");
        assertThat(planDe(pendiente)).isEqualTo("GRATUITO");
    }

    @Test
    void unValorIgualAlActualEs200SinCambios() throws Exception {
        UUID id = consultorio("SUSPENDIDO", "PAGO");

        cambiar(id, "{\"estado\":\"SUSPENDIDO\",\"plan\":\"PAGO\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("SUSPENDIDO")).andExpect(jsonPath("$.plan").value("PAGO"));

        assertThat(estadoDe(id)).isEqualTo("SUSPENDIDO");
    }
}
