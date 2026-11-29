package ar.turnos.clinica;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;

/** RN-SG-06 (design D10): ni texto clínico, ni nota, ni DNI en logs, auditoría ni rutas. */
@ExtendWith(OutputCaptureExtension.class)
class ClinicaSinDatosSensiblesIntegrationTest extends AbstractFichaApiTest {

    private static final String DNI = "55555555";

    @Test
    void lasCuatroOperacionesNoFiltranDatosClinicos(CapturedOutput salida) throws Exception {
        Clinica c = nuevoConsultorio();
        UUID p = paciente(c, DNI);
        String base = "/api/pacientes/" + p;

        mvc.perform(post(base + "/odontograma/registros").with(como(c.odontologo())).contentType(MediaType.APPLICATION_JSON)
                .content(registroJson(16, "OCLUSAL", "CARIES", NOTA, null))).andExpect(status().isCreated());
        mvc.perform(post(base + "/evoluciones").with(como(c.odontologo())).contentType(MediaType.APPLICATION_JSON)
                .content(evolucionJson(TEXTO, null, null))).andExpect(status().isCreated());
        mvc.perform(get(base + "/odontograma").with(como(c.odontologo()))).andExpect(status().isOk());
        mvc.perform(get(base + "/evoluciones").with(como(c.odontologo()))).andExpect(status().isOk());

        assertThat(salida.getAll()).doesNotContain(TEXTO, NOTA, DNI);
        String auditoria = jdbc.queryForObject(
                "select coalesce(string_agg(coalesce(datos::text, '') || ' ' || accion, ' '), '') from auditoria where consultorio_id = ?",
                String.class, c.id());
        assertThat(auditoria).contains("ODONTOGRAMA_REGISTRO", "EVOLUCION_REGISTRO", "FICHA_LEIDA")
                .doesNotContain(TEXTO, NOTA, DNI);
        // las rutas llevan solo el id del paciente: ni DNI ni datos clínicos
        assertThat(base).doesNotContain(DNI).doesNotContain(TEXTO).doesNotContain(NOTA);
    }

    @Test
    void unErrorTampocoFiltraElTexto(CapturedOutput salida) throws Exception {
        Clinica c = nuevoConsultorio();
        UUID p = paciente(c, DNI);
        mvc.perform(post("/api/pacientes/" + p + "/evoluciones").with(como(c.odontologo())).contentType(MediaType.APPLICATION_JSON)
                .content(evolucionJson(TEXTO, UUID.randomUUID(), null))).andExpect(status().isBadRequest());
        assertThat(salida.getAll()).doesNotContain(TEXTO, DNI);
    }
}
