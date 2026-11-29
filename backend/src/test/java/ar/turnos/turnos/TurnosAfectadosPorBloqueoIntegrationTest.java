package ar.turnos.turnos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import ar.turnos.consultorio.AbstractConfiguracionApiTest;

/** Spec "Turnos afectados por un bloqueo", por la API real (así se prueba el bean que inyecta BloqueoService). */
class TurnosAfectadosPorBloqueoIntegrationTest extends AbstractConfiguracionApiTest {

    private static final String DNI = "12345678";
    private static final String EMAIL = "paciente.afectado@example.com";
    private static final String TELEFONO = "+54 11 0000-0077";

    private UUID paciente(UUID consultorio) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into paciente (id, consultorio_id, dni, nombre, apellido, email, telefono) values (?, ?, ?, 'Paciente', 'Ficticio', ?, ?)",
                id, consultorio, DNI, EMAIL, TELEFONO);
        return id;
    }

    private UUID turno(Clinica c, UUID paciente, String inicio, String fin, String estado, boolean sobreturno) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into turno (id, consultorio_id, sillon_id, paciente_id, prestacion_id, inicio, fin, estado, origen, es_sobreturno) "
                + "values (?, ?, (select id from sillon where consultorio_id = ?), ?, (select id from prestacion where consultorio_id = ? and nombre = 'Consulta'), "
                + "?::timestamptz, ?::timestamptz, ?, 'CONSULTORIO', ?)",
                id, c.id(), c.id(), paciente, c.id(), inicio, fin, estado, sobreturno);
        return id;
    }

    private ResultActions bloquear(Clinica c, String inicioLocal, String finLocal) throws Exception {
        return mvc.perform(post("/api/bloqueos").with(como(c.odontologo())).contentType(MediaType.APPLICATION_JSON)
                .content("{\"inicio\":\"" + inicioLocal + "\",\"fin\":\"" + finLocal + "\",\"tipo\":\"FERIADO\"}"));
    }

    @Test
    void feriadoSobreUnTurnoConfirmadoLoListaYNoLoToca() throws Exception {
        Clinica c = nuevoConsultorio();
        UUID t = turno(c, paciente(c.id()), "2026-12-25T13:00:00Z", "2026-12-25T13:30:00Z", "CONFIRMADO", false);

        String cuerpo = bloquear(c, "2026-12-25T00:00", "2026-12-26T00:00").andExpect(status().isCreated())
                .andExpect(jsonPath("$.turnosAfectados", hasSize(1)))
                .andExpect(jsonPath("$.turnosAfectados[0].id").value(t.toString()))
                .andExpect(jsonPath("$.turnosAfectados[0].inicio").value(startsWith("2026-12-25T13:00")))
                .andExpect(jsonPath("$.turnosAfectados[0].paciente").value("Paciente Ficticio"))
                .andExpect(jsonPath("$.turnosAfectados[0].prestacion").value("Consulta"))
                .andReturn().getResponse().getContentAsString();

        assertThat(jdbc.queryForObject("select estado from turno where id = ?", String.class, t)).isEqualTo("CONFIRMADO");
        assertThat(cuerpo).doesNotContain(DNI, EMAIL, TELEFONO);
    }

    @Test
    void canceladosYContiguosQuedanFuera() throws Exception {
        Clinica c = nuevoConsultorio();
        UUID p = paciente(c.id());
        turno(c, p, "2026-12-25T13:00:00Z", "2026-12-25T13:30:00Z", "CANCELADO", false);
        turno(c, p, "2026-12-25T12:30:00Z", "2026-12-25T13:00:00Z", "RESERVADO", false);
        turno(c, p, "2026-12-25T14:00:00Z", "2026-12-25T14:30:00Z", "RESERVADO", false);

        bloquear(c, "2026-12-25T10:00", "2026-12-25T11:00").andExpect(status().isCreated())
                .andExpect(jsonPath("$.turnosAfectados", hasSize(0)));
    }

    @Test
    void superposicionParcialYSobreturnoOrdenadosPorInicio() throws Exception {
        Clinica c = nuevoConsultorio();
        UUID p = paciente(c.id());
        UUID sobre = turno(c, p, "2026-12-25T13:30:00Z", "2026-12-25T14:00:00Z", "CONFIRMADO", true);
        UUID parcial = turno(c, p, "2026-12-25T12:45:00Z", "2026-12-25T13:15:00Z", "RESERVADO", false);

        bloquear(c, "2026-12-25T10:00", "2026-12-25T11:00").andExpect(status().isCreated())
                .andExpect(jsonPath("$.turnosAfectados", hasSize(2)))
                .andExpect(jsonPath("$.turnosAfectados[0].id").value(parcial.toString()))
                .andExpect(jsonPath("$.turnosAfectados[1].id").value(sobre.toString()));
    }

    @Test
    void turnoDeOtroConsultorioNoSeIncluye() throws Exception {
        Clinica a = nuevoConsultorio();
        Clinica b = nuevoConsultorio();
        turno(b, paciente(b.id()), "2026-12-25T13:00:00Z", "2026-12-25T13:30:00Z", "CONFIRMADO", false);

        bloquear(a, "2026-12-25T00:00", "2026-12-26T00:00").andExpect(status().isCreated())
                .andExpect(jsonPath("$.turnosAfectados", hasSize(0)));
    }
}
