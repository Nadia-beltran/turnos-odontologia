package ar.turnos.turnos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import ar.turnos.auth.UsuarioSesion;

/** Spec patient-registry (C-12): búsqueda, alta, ficha con ausencias y edición por la API real. */
class PacienteApiIntegrationTest extends AbstractAgendaApiTest {

    private ResultActions buscar(UsuarioSesion u, String q) throws Exception {
        return mvc.perform(get("/api/pacientes").param("q", q).with(como(u)));
    }

    private ResultActions alta(UsuarioSesion u, String dni) throws Exception {
        return mvc.perform(post("/api/pacientes").with(como(u)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"dni\":\"" + dni + "\",\"nombre\":\"Paciente\",\"apellido\":\"Ficticio\","
                        + "\"email\":\"paciente.ficticio@example.com\",\"telefono\":\"+54 11 0000-0000\"}"));
    }

    @Test
    void buscaPorDniConPuntosYPorPrefijoDeApellidoSoloEnSuConsultorio() throws Exception {
        Clinica a = nuevoConsultorio();
        Clinica b = nuevoConsultorio();
        UUID ficticio = paciente(a.id(), "33333333", "Ficticio");
        paciente(a.id(), "44444444", "Figueroa");
        paciente(a.id(), "55555555", "Gomez");
        paciente(b.id(), "66666666", "Fideo");

        buscar(a.recepcion(), "33.333.333").andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(ficticio.toString()));
        buscar(a.recepcion(), "fi").andExpect(status().isOk())
                .andExpect(jsonPath("$[*].apellido", contains("Ficticio", "Figueroa")));
        buscar(a.recepcion(), "66666666").andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void busquedaCortaOVaciaResponde400() throws Exception {
        Clinica c = nuevoConsultorio();
        buscar(c.recepcion(), "f").andExpect(status().isBadRequest());
        buscar(c.recepcion(), "  ").andExpect(status().isBadRequest());
        mvc.perform(get("/api/pacientes").with(como(c.recepcion()))).andExpect(status().isBadRequest());
    }

    @Test
    void altaNormalizaElDniYUnDuplicadoResponde409() throws Exception {
        Clinica c = nuevoConsultorio();

        alta(c.recepcion(), "22.222.222").andExpect(status().isCreated()).andExpect(jsonPath("$.dni").value("22222222"));
        alta(c.recepcion(), "22222222").andExpect(status().isConflict());
        alta(c.recepcion(), "123").andExpect(status().isBadRequest());

        assertThat(contar("select count(*) from paciente where consultorio_id = ?", c.id())).isEqualTo(1);
    }

    @Test
    void fichaTraeTurnosDelMasRecienteYElContadorDeAusencias() throws Exception {
        Clinica c = nuevoConsultorio();
        UUID p = paciente(c.id(), "33333333", "Ficticio");
        turno(c.id(), p, "2026-11-20T13:00:00Z", "AUSENTE", false);
        turno(c.id(), p, "2026-11-22T13:00:00Z", "AUSENTE", false);
        turno(c.id(), p, "2026-11-24T13:00:00Z", "ATENDIDO", false);
        UUID ultimo = turno(c.id(), p, "2026-12-05T13:00:00Z", "CANCELADO", false);

        mvc.perform(get("/api/pacientes/" + p).with(como(c.odontologo()))).andExpect(status().isOk())
                .andExpect(jsonPath("$.paciente.dni").value("33333333"))
                .andExpect(jsonPath("$.ausencias").value(2))
                .andExpect(jsonPath("$.turnos", hasSize(4)))
                .andExpect(jsonPath("$.turnos[0].id").value(ultimo.toString()))
                .andExpect(jsonPath("$.turnos[0].inicio").value("2026-12-05T10:00:00-03:00"));
    }

    @Test
    void fichaYEdicionDeUnPacienteAjenoResponden404() throws Exception {
        Clinica a = nuevoConsultorio();
        Clinica b = nuevoConsultorio();
        UUID pb = paciente(b.id(), "33333333", "Ficticio");

        mvc.perform(get("/api/pacientes/" + pb).with(como(a.recepcion()))).andExpect(status().isNotFound());
        mvc.perform(put("/api/pacientes/" + pb).with(como(a.recepcion())).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":\"X\",\"apellido\":\"Y\",\"email\":\"x@example.com\",\"telefono\":\"1\"}"))
                .andExpect(status().isNotFound());
        assertThat(jdbc.queryForObject("select nombre from paciente where id = ?", String.class, pb)).isEqualTo("Paciente");
    }

    @Test
    void edicionCambiaElTelefonoMantieneElDniYAudita() throws Exception {
        Clinica c = nuevoConsultorio();
        UUID p = paciente(c.id(), "33333333", "Ficticio");

        mvc.perform(put("/api/pacientes/" + p).with(como(c.recepcion())).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":\"Paciente\",\"apellido\":\"Ficticio\",\"email\":\"paciente.33333333@example.com\","
                        + "\"telefono\":\"+54 11 0000-0099\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.telefono").value("+54 11 0000-0099"))
                .andExpect(jsonPath("$.dni").value("33333333"));

        assertThat(jdbc.queryForObject("select datos->>'telefono' from auditoria where accion = 'PACIENTE_ACTUALIZADO' and entidad_id = ?",
                String.class, p)).isEqualTo("+54 11 0000-0001");
    }

    @Test
    void edicionSinTelefonoResponde400() throws Exception {
        Clinica c = nuevoConsultorio();
        UUID p = paciente(c.id(), "33333333", "Ficticio");

        mvc.perform(put("/api/pacientes/" + p).with(como(c.recepcion())).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":\"Paciente\",\"apellido\":\"Ficticio\",\"email\":\"a@example.com\"}"))
                .andExpect(status().isBadRequest());
    }
}
