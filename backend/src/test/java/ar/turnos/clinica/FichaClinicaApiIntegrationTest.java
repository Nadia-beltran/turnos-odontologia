package ar.turnos.clinica;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import ar.turnos.auth.Rol;
import ar.turnos.auth.UsuarioSesion;

/** Specs clinical-record-access, dental-chart y clinical-notes por la API real (MockMvc con sesión). */
class FichaClinicaApiIntegrationTest extends AbstractFichaApiTest {

    private ResultActions json(MockHttpServletRequestBuilder req, UsuarioSesion quien, String cuerpo) throws Exception {
        return mvc.perform(req.with(como(quien)).contentType(MediaType.APPLICATION_JSON).content(cuerpo));
    }

    private static String ruta(UUID paciente, String seccion) {
        return "/api/pacientes/" + paciente + "/" + seccion;
    }

    @Test
    void odontologoLeeYEscribeSobreUnPacienteDeSuConsultorio() throws Exception {
        Clinica c = nuevoConsultorio();
        UUID p = paciente(c, "11111111");

        json(post(ruta(p, "odontograma/registros")), c.odontologo(), registroJson(16, "OCLUSAL", "CARIES", NOTA, null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.pieza").value(16))
                .andExpect(jsonPath("$.registradoPor").value(c.odontologo().usuarioId().toString()))
                .andExpect(jsonPath("$.registradoAt").exists());
        mvc.perform(get(ruta(p, "odontograma")).with(como(c.odontologo())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vigente.length()").value(1))
                .andExpect(jsonPath("$.historial.length()").value(1));

        json(post(ruta(p, "evoluciones")), c.odontologo(), evolucionJson(TEXTO, null, null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.autorId").value(c.odontologo().usuarioId().toString()))
                .andExpect(jsonPath("$.rectificada").value(false));
        mvc.perform(get(ruta(p, "evoluciones")).with(como(c.odontologo())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void recepcionRecibe403EnLasCuatroOperaciones() throws Exception {
        Clinica c = nuevoConsultorio();
        UUID p = paciente(c, "11111111");
        mvc.perform(get(ruta(p, "odontograma")).with(como(c.recepcion()))).andExpect(status().isForbidden());
        mvc.perform(get(ruta(p, "evoluciones")).with(como(c.recepcion()))).andExpect(status().isForbidden());
        json(post(ruta(p, "odontograma/registros")), c.recepcion(), registroJson(16, "OCLUSAL", "CARIES", null, null))
                .andExpect(status().isForbidden());
        json(post(ruta(p, "evoluciones")), c.recepcion(), evolucionJson(TEXTO, null, null)).andExpect(status().isForbidden());
        assertThat(contar("select count(*) from odontograma_registro where paciente_id = ?", p)).isZero();
        assertThat(contar("select count(*) from evolucion_clinica where paciente_id = ?", p)).isZero();
    }

    @Test
    void sinSesionRecibe401() throws Exception {
        Clinica c = nuevoConsultorio();
        UUID p = paciente(c, "11111111");
        mvc.perform(get(ruta(p, "odontograma"))).andExpect(status().isUnauthorized());
        mvc.perform(get(ruta(p, "evoluciones"))).andExpect(status().isUnauthorized());
        mvc.perform(post(ruta(p, "evoluciones")).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(evolucionJson(TEXTO, null, null))).andExpect(status().isUnauthorized());
        mvc.perform(post(ruta(p, "odontograma/registros")).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(registroJson(16, "OCLUSAL", "CARIES", null, null))).andExpect(status().isUnauthorized());
    }

    @Test
    void adminSaasQuedaAfuera() throws Exception {
        Clinica c = nuevoConsultorio();
        UUID p = paciente(c, "11111111");
        var admin = new UsuarioSesion(UUID.randomUUID(), null, Rol.ADMIN_SAAS, "admin@example.com");
        mvc.perform(get(ruta(p, "odontograma")).with(como(admin))).andExpect(status().isForbidden());
        json(post(ruta(p, "evoluciones")), admin, evolucionJson(TEXTO, null, null)).andExpect(status().isForbidden());
    }

    @Test
    void pacienteDeOtroConsultorioDa404IgualQueUnIdInexistente() throws Exception {
        Clinica a = nuevoConsultorio();
        Clinica b = nuevoConsultorio();
        UUID deB = paciente(b, "22222222");
        UUID inexistente = UUID.randomUUID();

        for (String seccion : new String[] { "odontograma", "evoluciones" }) {
            String ajeno = mvc.perform(get(ruta(deB, seccion)).with(como(a.odontologo()))).andExpect(status().isNotFound())
                    .andReturn().getResponse().getContentAsString();
            String ninguno = mvc.perform(get(ruta(inexistente, seccion)).with(como(a.odontologo())))
                    .andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
            assertThat(detalle(ajeno)).isEqualTo(detalle(ninguno));
        }
    }

    private static String detalle(String problemJson) {
        return com.jayway.jsonpath.JsonPath.read(problemJson, "$.detail");
    }

    @Test
    void escrituraSobrePacienteDeBDa404SinRegistros() throws Exception {
        Clinica a = nuevoConsultorio();
        Clinica b = nuevoConsultorio();
        UUID deB = paciente(b, "22222222");
        json(post(ruta(deB, "odontograma/registros")), a.odontologo(), registroJson(16, "OCLUSAL", "CARIES", null, null))
                .andExpect(status().isNotFound());
        json(post(ruta(deB, "evoluciones")), a.odontologo(), evolucionJson(TEXTO, null, null)).andExpect(status().isNotFound());
        assertThat(contar("select count(*) from odontograma_registro where paciente_id = ?", deB)).isZero();
        assertThat(contar("select count(*) from evolucion_clinica where paciente_id = ?", deB)).isZero();
    }

    @Test
    void putPatchYDeleteDan405() throws Exception {
        Clinica c = nuevoConsultorio();
        UUID p = paciente(c, "11111111");
        for (String seccion : new String[] { "odontograma", "odontograma/registros", "evoluciones" }) {
            json(put(ruta(p, seccion)), c.odontologo(), "{}").andExpect(status().isMethodNotAllowed());
            json(patch(ruta(p, seccion)), c.odontologo(), "{}").andExpect(status().isMethodNotAllowed());
            mvc.perform(delete(ruta(p, seccion)).with(como(c.odontologo()))).andExpect(status().isMethodNotAllowed());
        }
    }

    @Test
    void erroresEnFormatoProblemDetails() throws Exception {
        Clinica c = nuevoConsultorio();
        UUID p = paciente(c, "11111111");

        // pieza FDI inexistente -> 400
        json(post(ruta(p, "odontograma/registros")), c.odontologo(), registroJson(19, "OCLUSAL", "CARIES", null, null))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400));
        // referencia inexistente -> 400
        json(post(ruta(p, "odontograma/registros")), c.odontologo(), registroJson(16, "OCLUSAL", "CARIES", null, UUID.randomUUID()))
                .andExpect(status().isBadRequest());
        // estado fuera del catálogo -> 400
        json(post(ruta(p, "odontograma/registros")), c.odontologo(), registroJson(16, "OCLUSAL", "INVENTADO", null, null))
                .andExpect(status().isBadRequest());
        // texto en blanco -> 400
        json(post(ruta(p, "evoluciones")), c.odontologo(), evolucionJson("  ", null, null)).andExpect(status().isBadRequest());
        // turno inexistente -> 400
        json(post(ruta(p, "evoluciones")), c.odontologo(), evolucionJson(TEXTO, UUID.randomUUID(), null))
                .andExpect(status().isBadRequest());

        // ya corregido -> 409
        String creado = json(post(ruta(p, "odontograma/registros")), c.odontologo(), registroJson(16, "OCLUSAL", "CARIES", null, null))
                .andReturn().getResponse().getContentAsString();
        UUID original = UUID.fromString(com.jayway.jsonpath.JsonPath.read(creado, "$.id"));
        json(post(ruta(p, "odontograma/registros")), c.odontologo(), registroJson(16, "OCLUSAL", "OBTURADO", null, original))
                .andExpect(status().isCreated());
        json(post(ruta(p, "odontograma/registros")), c.odontologo(), registroJson(16, "OCLUSAL", "SANO", null, original))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.status").value(409));

        String evo = json(post(ruta(p, "evoluciones")), c.odontologo(), evolucionJson(TEXTO, null, null))
                .andReturn().getResponse().getContentAsString();
        UUID evoOriginal = UUID.fromString(com.jayway.jsonpath.JsonPath.read(evo, "$.id"));
        json(post(ruta(p, "evoluciones")), c.odontologo(), evolucionJson("TEXTO-RECTIFICADO-FICTICIO", null, evoOriginal))
                .andExpect(status().isCreated());
        json(post(ruta(p, "evoluciones")), c.odontologo(), evolucionJson("TEXTO-RECTIFICADO-FICTICIO", null, evoOriginal))
                .andExpect(status().isConflict());
    }
}
