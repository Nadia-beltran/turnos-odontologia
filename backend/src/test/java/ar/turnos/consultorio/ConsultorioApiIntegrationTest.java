package ar.turnos.consultorio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/** Specs clinic-profile: consulta, edición, slug y reglas acotadas de {@code /api/consultorio}. */
class ConsultorioApiIntegrationTest extends AbstractConfiguracionApiTest {

    private static String json(String nombre, String slug, int anticipacion, int horizonte, int recordatorio) {
        return "{\"nombre\":" + (nombre == null ? "null" : "\"" + nombre + "\"") + ",\"slug\":\"" + slug
                + "\",\"emailContacto\":\"contacto.nuevo@example.com\",\"telefono\":\"1155550000\","
                + "\"direccion\":\"Calle Ficticia 123\",\"anticipacionMinimaReservaMin\":" + anticipacion
                + ",\"horizonteReservaDias\":" + horizonte + ",\"horasRecordatorio\":" + recordatorio + "}";
    }

    private String slugDe(UUID consultorio) {
        return jdbc.queryForObject("select slug from consultorio where id = ?", String.class, consultorio);
    }

    private ResultActions editar(Clinica c, UsuarioSesionTipo quien, String body) throws Exception {
        var sesion = quien == UsuarioSesionTipo.ODONTOLOGO ? c.odontologo() : c.recepcion();
        return mvc.perform(put("/api/consultorio").with(como(sesion)).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private enum UsuarioSesionTipo { ODONTOLOGO, RECEPCION }

    // --- Consulta ---

    @Test
    void odontologoConsultaSuConsultorioConLasReglasPorDefecto() throws Exception {
        Clinica c = nuevoConsultorio();

        mvc.perform(get("/api/consultorio").with(como(c.odontologo())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Consultorio Prueba"))
                .andExpect(jsonPath("$.slug").value(slugDe(c.id())))
                .andExpect(jsonPath("$.emailContacto").value(c.email()))
                .andExpect(jsonPath("$.zonaHoraria").value("America/Argentina/Buenos_Aires"))
                .andExpect(jsonPath("$.estado").value("PENDIENTE_VERIFICACION"))
                .andExpect(jsonPath("$.anticipacionMinimaReservaMin").value(60))
                .andExpect(jsonPath("$.horizonteReservaDias").value(60))
                .andExpect(jsonPath("$.horasRecordatorio").value(48));
    }

    @Test
    void recepcionTambienLeeYCadaUnoVeSoloElSuyo() throws Exception {
        Clinica a = nuevoConsultorio();
        Clinica b = nuevoConsultorio();

        mvc.perform(get("/api/consultorio").with(como(a.recepcion())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emailContacto").value(a.email()));
        mvc.perform(get("/api/consultorio").with(como(b.odontologo())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emailContacto").value(b.email()));
    }

    @Test
    void sinSesionResponde401EnProblemDetails() throws Exception {
        mvc.perform(get("/api/consultorio"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401));
    }

    // --- Edición ---

    @Test
    void edicionValidaActualizaYAudita() throws Exception {
        Clinica c = nuevoConsultorio();
        String slugAntes = slugDe(c.id());

        editar(c, UsuarioSesionTipo.ODONTOLOGO, json("Consultorio Prueba Sur", "consultorio-prueba-sur-" + c.id().toString().substring(0, 6), 90, 30, 72))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Consultorio Prueba Sur"))
                .andExpect(jsonPath("$.anticipacionMinimaReservaMin").value(90))
                .andExpect(jsonPath("$.horizonteReservaDias").value(30))
                .andExpect(jsonPath("$.horasRecordatorio").value(72));

        assertThat(jdbc.queryForMap("select nombre, telefono, direccion, email_contacto, horas_recordatorio from consultorio where id = ?", c.id()))
                .containsEntry("nombre", "Consultorio Prueba Sur").containsEntry("telefono", "1155550000")
                .containsEntry("direccion", "Calle Ficticia 123").containsEntry("email_contacto", "contacto.nuevo@example.com")
                .containsEntry("horas_recordatorio", 72);
        Map<String, Object> fila = jdbc.queryForMap("select usuario_id, entidad_id, datos::text as datos from auditoria "
                + "where accion = 'CONSULTORIO_ACTUALIZADO' and consultorio_id = ?", c.id());
        assertThat(fila).containsEntry("usuario_id", c.odontologo().usuarioId()).containsEntry("entidad_id", c.id());
        assertThat((String) fila.get("datos")).contains("Consultorio Prueba").contains(slugAntes).contains("48");
    }

    @Test
    void recepcionNoPuedeEditar() throws Exception {
        Clinica c = nuevoConsultorio();

        editar(c, UsuarioSesionTipo.RECEPCION, json("Intento", slugDe(c.id()), 60, 60, 48)).andExpect(status().isForbidden());

        assertThat(jdbc.queryForObject("select nombre from consultorio where id = ?", String.class, c.id())).isEqualTo("Consultorio Prueba");
        assertThat(contar("select count(*) from auditoria where accion = 'CONSULTORIO_ACTUALIZADO' and consultorio_id = ?", c.id())).isZero();
    }

    @Test
    void sinNombreResponde400ConElCampoYNoCambiaNada() throws Exception {
        Clinica c = nuevoConsultorio();

        editar(c, UsuarioSesionTipo.ODONTOLOGO, json(null, slugDe(c.id()), 60, 60, 48))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(hasItem("nombre")));
        editar(c, UsuarioSesionTipo.ODONTOLOGO, json("   ", slugDe(c.id()), 60, 60, 48))
                .andExpect(status().isBadRequest());

        assertThat(jdbc.queryForObject("select nombre from consultorio where id = ?", String.class, c.id())).isEqualTo("Consultorio Prueba");
    }

    // --- Slug ---

    @Test
    void slugConFormatoInvalidoResponde400() throws Exception {
        Clinica c = nuevoConsultorio();
        for (String invalido : new String[] { "Mi Consultorio", "-empieza", "termina-", "ab", "doble--guion", "x".repeat(61) }) {
            editar(c, UsuarioSesionTipo.ODONTOLOGO, json("Nombre", invalido, 60, 60, 48))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[*].field").value(hasItem("slug")));
        }
    }

    @Test
    void slugDeOtroConsultorioResponde409YNoCambia() throws Exception {
        Clinica a = nuevoConsultorio();
        Clinica b = nuevoConsultorio();
        String slugAntes = slugDe(a.id());

        editar(a, UsuarioSesionTipo.ODONTOLOGO, json("Nombre", slugDe(b.id()), 60, 60, 48))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(409));

        assertThat(slugDe(a.id())).isEqualTo(slugAntes);
    }

    @Test
    void mantenerElSlugPropioNoEsConflicto() throws Exception {
        Clinica c = nuevoConsultorio();

        editar(c, UsuarioSesionTipo.ODONTOLOGO, json("Otro nombre", slugDe(c.id()), 60, 60, 48))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Otro nombre"));
    }

    // --- Reglas acotadas ---

    @Test
    void recordatorioDe24HorasSeRechazaYDe25SeAcepta() throws Exception {
        Clinica c = nuevoConsultorio();
        String slug = slugDe(c.id());

        editar(c, UsuarioSesionTipo.ODONTOLOGO, json("Nombre", slug, 60, 60, 24))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(hasItem("horasRecordatorio")));
        editar(c, UsuarioSesionTipo.ODONTOLOGO, json("Nombre", slug, 60, 60, 25))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.horasRecordatorio").value(25));
        editar(c, UsuarioSesionTipo.ODONTOLOGO, json("Nombre", slug, 60, 60, 169)).andExpect(status().isBadRequest());
        assertThat(contar("select horas_recordatorio from consultorio where id = ?", c.id())).isEqualTo(25);
    }

    @Test
    void horizonteCeroYAnticipacionFueraDeRangoSeRechazan() throws Exception {
        Clinica c = nuevoConsultorio();
        String slug = slugDe(c.id());

        editar(c, UsuarioSesionTipo.ODONTOLOGO, json("Nombre", slug, 60, 0, 48)).andExpect(status().isBadRequest());
        editar(c, UsuarioSesionTipo.ODONTOLOGO, json("Nombre", slug, 60, 366, 48)).andExpect(status().isBadRequest());
        editar(c, UsuarioSesionTipo.ODONTOLOGO, json("Nombre", slug, -1, 60, 48)).andExpect(status().isBadRequest());
        editar(c, UsuarioSesionTipo.ODONTOLOGO, json("Nombre", slug, 10081, 60, 48)).andExpect(status().isBadRequest());
        editar(c, UsuarioSesionTipo.ODONTOLOGO, json("Nombre", slug, 0, 1, 168)).andExpect(status().isOk());
        editar(c, UsuarioSesionTipo.ODONTOLOGO, json("Nombre", slug, 10080, 365, 48)).andExpect(status().isOk());
    }
}
