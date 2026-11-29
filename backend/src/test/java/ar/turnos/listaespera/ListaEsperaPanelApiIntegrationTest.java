package ar.turnos.listaespera;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import ar.turnos.auth.Rol;

/** Spec waitlist, "Lista de espera en el panel" y "Baja de una inscripción desde el panel". Ahora = 2026-12-01 12:00Z. */
class ListaEsperaPanelApiIntegrationTest extends AbstractListaEsperaTest {

    private String estado(UUID id) {
        return jdbc.queryForObject("select estado from inscripcion_espera where id = ?", String.class, id);
    }

    private UUID inscripcionDe(Clinica c, String estado) {
        return inscripcion(c.consultorio(), paciente(c.consultorio(), dniNuevo()), null, "2026-12-01", "2026-12-20", estado, AHORA);
    }

    @Test
    void listadoSoloDelConsultorioYSinDniNiTokens() throws Exception {
        UUID primera = inscripcion(a.consultorio(), paciente(a.consultorio(), dniNuevo()), null, "2026-12-01", "2026-12-20", "ACTIVA",
                AHORA.minusSeconds(7200));
        UUID segunda = inscripcion(a.consultorio(), paciente(a.consultorio(), dniNuevo()), a.consulta(), "2026-12-01", "2026-12-20", "ACTIVA",
                AHORA.minusSeconds(3600));
        inscripcionDe(a, "CANCELADA");
        inscripcionDe(b, "ACTIVA");
        Instant manana = Instant.parse("2026-12-02T13:00:00Z");
        UUID tomada = oferta(a, turno(a, a.paciente(), manana, "CANCELADO", false), manana, "TOMADA", manana.minusSeconds(3600));
        envio(a.consultorio(), tomada, primera);
        envio(a.consultorio(), tomada, segunda);
        Instant ayer = Instant.parse("2026-11-30T13:00:00Z");
        oferta(a, turno(a, a.paciente(), ayer, "CANCELADO", false), ayer, "EXPIRADA", ayer.minusSeconds(3600));
        oferta(b, turno(b, b.paciente(), manana, "CANCELADO", false), manana, "ABIERTA", manana.minusSeconds(3600));

        mvc.perform(get("/api/lista-espera").with(como(a.consultorio(), Rol.RECEPCION))).andExpect(status().isOk())
                .andExpect(jsonPath("$.inscripciones", hasSize(2))).andExpect(jsonPath("$.inscripciones[0].id").value(primera.toString()))
                .andExpect(jsonPath("$.inscripciones[0].nombre").value("Paciente")).andExpect(jsonPath("$.inscripciones[0].apellido").value("Ficticio"))
                .andExpect(jsonPath("$.inscripciones[1].prestacion").value("Consulta"))
                .andExpect(jsonPath("$.ofertas", hasSize(1))).andExpect(jsonPath("$.ofertas[0].estado").value("TOMADA"))
                .andExpect(jsonPath("$.ofertas[0].envios").value(2)).andExpect(jsonPath("$.ofertas[0].prestacion").value("Consulta"))
                .andExpect(content().string(not(containsString("dni")))).andExpect(content().string(not(containsString("token"))));
    }

    @Test
    void bajaDeUnaInscripcionActiva() throws Exception {
        UUID id = inscripcionDe(a, "ACTIVA");

        mvc.perform(delete("/api/lista-espera/" + id).with(como(a.consultorio(), Rol.ODONTOLOGO))).andExpect(status().isNoContent());

        assertThat(estado(id)).isEqualTo("CANCELADA");
        assertThat(auditorias("INSCRIPCION_ESPERA_CANCELADA", id)).isEqualTo(1);
    }

    @Test
    void bajaDeUnaYaCanceladaEs204SinAuditar() throws Exception {
        UUID id = inscripcionDe(a, "CANCELADA");

        mvc.perform(delete("/api/lista-espera/" + id).with(como(a.consultorio(), Rol.RECEPCION))).andExpect(status().isNoContent());

        assertThat(auditorias("INSCRIPCION_ESPERA_CANCELADA", id)).isZero();
    }

    @Test
    void bajaDeUnaAsignadaOVencidaEs409() throws Exception {
        for (String estado : new String[] { "ASIGNADA", "VENCIDA" }) {
            UUID id = inscripcionDe(a, estado);
            mvc.perform(delete("/api/lista-espera/" + id).with(como(a.consultorio(), Rol.RECEPCION))).andExpect(status().isConflict());
            assertThat(estado(id)).isEqualTo(estado);
        }
    }

    @Test
    void bajaDeOtroConsultorioEs404YNoCambia() throws Exception {
        UUID ajena = inscripcionDe(b, "ACTIVA");

        mvc.perform(delete("/api/lista-espera/" + ajena).with(como(a.consultorio(), Rol.ODONTOLOGO))).andExpect(status().isNotFound());

        assertThat(estado(ajena)).isEqualTo("ACTIVA");
    }

    @Test
    void sinSesionEs401YConOtroRolEs403() throws Exception {
        mvc.perform(get("/api/lista-espera")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/lista-espera").with(como(a.consultorio(), Rol.ADMIN_SAAS))).andExpect(status().isForbidden());
        mvc.perform(delete("/api/lista-espera/" + UUID.randomUUID()).with(como(a.consultorio(), Rol.ADMIN_SAAS))).andExpect(status().isForbidden());
    }
}
