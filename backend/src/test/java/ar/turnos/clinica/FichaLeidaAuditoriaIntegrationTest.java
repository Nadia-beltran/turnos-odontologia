package ar.turnos.clinica;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

/** RN-CL-02: cada lectura exitosa de la ficha deja una fila FICHA_LEIDA; el rechazo no deja ninguna. */
class FichaLeidaAuditoriaIntegrationTest extends AbstractFichaApiTest {

    private List<Map<String, Object>> filas(UUID consultorio) {
        return jdbc.queryForList("select usuario_id, entidad, entidad_id, datos->>'seccion' as seccion from auditoria "
                + "where accion = 'FICHA_LEIDA' and consultorio_id = ? order by id", consultorio);
    }

    @Test
    void cadaLecturaDejaUnaFilaConSeccionUsuarioYPaciente() throws Exception {
        Clinica c = nuevoConsultorio();
        UUID p = paciente(c, "11111111");

        mvc.perform(get("/api/pacientes/" + p + "/odontograma").with(como(c.odontologo()))).andExpect(status().isOk());
        mvc.perform(get("/api/pacientes/" + p + "/evoluciones").with(como(c.odontologo()))).andExpect(status().isOk());

        List<Map<String, Object>> filas = filas(c.id());
        assertThat(filas).hasSize(2);
        assertThat(filas).extracting(f -> f.get("seccion")).containsExactly("ODONTOGRAMA", "EVOLUCIONES");
        assertThat(filas).allSatisfy(f -> {
            assertThat(f.get("usuario_id")).isEqualTo(c.odontologo().usuarioId());
            assertThat(f.get("entidad")).isEqualTo("paciente");
            assertThat(f.get("entidad_id")).isEqualTo(p);
        });
    }

    @Test
    void dosLecturasSeguidasDejanDosFilas() throws Exception {
        Clinica c = nuevoConsultorio();
        UUID p = paciente(c, "11111111");
        mvc.perform(get("/api/pacientes/" + p + "/odontograma").with(como(c.odontologo()))).andExpect(status().isOk());
        mvc.perform(get("/api/pacientes/" + p + "/odontograma").with(como(c.odontologo()))).andExpect(status().isOk());
        assertThat(filas(c.id())).hasSize(2);
    }

    @Test
    void elRechazoPorRolOPorPacienteAjenoNoDejaFila() throws Exception {
        Clinica a = nuevoConsultorio();
        Clinica b = nuevoConsultorio();
        UUID deA = paciente(a, "11111111");
        UUID deB = paciente(b, "22222222");

        mvc.perform(get("/api/pacientes/" + deA + "/odontograma").with(como(a.recepcion()))).andExpect(status().isForbidden());
        mvc.perform(get("/api/pacientes/" + deB + "/evoluciones").with(como(a.odontologo()))).andExpect(status().isNotFound());
        mvc.perform(get("/api/pacientes/" + UUID.randomUUID() + "/odontograma").with(como(a.odontologo())))
                .andExpect(status().isNotFound());

        assertThat(filas(a.id())).isEmpty();
        assertThat(filas(b.id())).isEmpty();
    }
}
