package ar.turnos.consultorio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import ar.turnos.auth.UsuarioSesion;

/** Specs opening-hours: consulta, reemplazo atómico, validación y aislamiento de {@code /api/consultorio/horarios}. */
class HorarioApiIntegrationTest extends AbstractConfiguracionApiTest {

    private static String franja(int dia, String inicio, String fin) {
        return "{\"diaSemana\":" + dia + ",\"horaInicio\":\"" + inicio + "\",\"horaFin\":\"" + fin + "\"}";
    }

    private ResultActions reemplazar(UsuarioSesion quien, String... franjas) throws Exception {
        return mvc.perform(put("/api/consultorio/horarios").with(como(quien)).contentType(MediaType.APPLICATION_JSON)
                .content("[" + String.join(",", franjas) + "]"));
    }

    private List<String> franjasEnBase(Clinica c) {
        return jdbc.queryForList("select dia_semana || ' ' || to_char(hora_inicio, 'HH24:MI') || '-' || to_char(hora_fin, 'HH24:MI') "
                + "from horario_atencion where consultorio_id = ? order by dia_semana, hora_inicio", String.class, c.id());
    }

    @Test
    void horarioPorDefectoYLecturaPorRecepcion() throws Exception {
        Clinica c = nuevoConsultorio();

        for (UsuarioSesion quien : List.of(c.odontologo(), c.recepcion())) {
            mvc.perform(get("/api/consultorio/horarios").with(como(quien)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(5)))
                    .andExpect(jsonPath("$[0].diaSemana").value(1))
                    .andExpect(jsonPath("$[0].horaInicio").value(startsWith("09:00")))
                    .andExpect(jsonPath("$[4].diaSemana").value(5))
                    .andExpect(jsonPath("$[4].horaFin").value(startsWith("18:00")));
        }
    }

    @Test
    void dosFranjasElMismoDiaReemplazanTodoYAuditan() throws Exception {
        Clinica c = nuevoConsultorio();

        reemplazar(c.odontologo(), franja(1, "09:00", "13:00"), franja(1, "15:00", "19:00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[1].horaInicio").value(startsWith("15:00")));

        assertThat(franjasEnBase(c)).containsExactly("1 09:00-13:00", "1 15:00-19:00");
        Map<String, Object> fila = jdbc.queryForMap("select usuario_id, datos::text as datos from auditoria "
                + "where accion = 'HORARIOS_REEMPLAZADOS' and consultorio_id = ?", c.id());
        assertThat(fila).containsEntry("usuario_id", c.odontologo().usuarioId());
        assertThat((String) fila.get("datos")).contains("18:00"); // el horario anterior (lunes a viernes 9 a 18)
    }

    @Test
    void recepcionNoPuedeReemplazar() throws Exception {
        Clinica c = nuevoConsultorio();

        reemplazar(c.recepcion(), franja(1, "09:00", "10:00")).andExpect(status().isForbidden());

        assertThat(franjasEnBase(c)).hasSize(5);
    }

    @Test
    void franjasSuperpuestasResponden400SinCambios() throws Exception {
        Clinica c = nuevoConsultorio();

        reemplazar(c.odontologo(), franja(2, "09:00", "13:00"), franja(2, "12:00", "16:00"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        assertThat(franjasEnBase(c)).hasSize(5).contains("2 09:00-18:00");
        assertThat(contar("select count(*) from auditoria where accion = 'HORARIOS_REEMPLAZADOS' and consultorio_id = ?", c.id())).isZero();
    }

    @Test
    void franjasContiguasSeAceptan() throws Exception {
        Clinica c = nuevoConsultorio();

        reemplazar(c.odontologo(), franja(2, "09:00", "13:00"), franja(2, "13:00", "17:00")).andExpect(status().isOk());

        assertThat(franjasEnBase(c)).containsExactly("2 09:00-13:00", "2 13:00-17:00");
    }

    @Test
    void finAntesDelInicioYDiaFueraDeRangoResponden400() throws Exception {
        Clinica c = nuevoConsultorio();

        reemplazar(c.odontologo(), franja(1, "18:00", "09:00")).andExpect(status().isBadRequest());
        reemplazar(c.odontologo(), franja(8, "09:00", "18:00")).andExpect(status().isBadRequest());
        reemplazar(c.odontologo(), franja(0, "09:00", "18:00")).andExpect(status().isBadRequest());

        assertThat(franjasEnBase(c)).hasSize(5);
    }

    @Test
    void reemplazoVacioEnANoTocaAB() throws Exception {
        Clinica a = nuevoConsultorio();
        Clinica b = nuevoConsultorio();

        reemplazar(a.odontologo()).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));

        assertThat(franjasEnBase(a)).isEmpty();
        assertThat(franjasEnBase(b)).hasSize(5);
    }
}
