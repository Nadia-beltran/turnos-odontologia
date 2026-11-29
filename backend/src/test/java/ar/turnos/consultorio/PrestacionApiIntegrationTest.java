package ar.turnos.consultorio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import ar.turnos.auth.UsuarioSesion;

/** Specs treatment-catalog: listado, alta, edición, validaciones, baja lógica y aislamiento de {@code /api/prestaciones}. */
class PrestacionApiIntegrationTest extends AbstractConfiguracionApiTest {

    private static String body(String nombre, int duracion, boolean reservable, Boolean activa) {
        return "{\"nombre\":\"" + nombre + "\",\"duracionMin\":" + duracion + ",\"reservableOnline\":" + reservable
                + (activa == null ? "" : ",\"activa\":" + activa) + "}";
    }

    private ResultActions crear(UsuarioSesion quien, String json) throws Exception {
        return mvc.perform(post("/api/prestaciones").with(como(quien)).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private ResultActions editar(UsuarioSesion quien, UUID id, String json) throws Exception {
        return mvc.perform(put("/api/prestaciones/" + id).with(como(quien)).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private UUID idDe(Clinica c, String nombre) {
        return jdbc.queryForObject("select id from prestacion where consultorio_id = ? and nombre = ?", UUID.class, c.id(), nombre);
    }

    private int cuantas(Clinica c) {
        return contar("select count(*) from prestacion where consultorio_id = ?", c.id());
    }

    @Test
    void listaLasSugeridasOrdenadasPorNombreYRecepcionTambienLee() throws Exception {
        Clinica c = nuevoConsultorio();

        for (UsuarioSesion quien : new UsuarioSesion[] { c.odontologo(), c.recepcion() }) {
            mvc.perform(get("/api/prestaciones").with(como(quien)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[*].nombre").value(contains("Arreglo/obturación", "Consulta", "Control", "Extracción", "Limpieza")))
                    .andExpect(jsonPath("$[*].duracionMin").value(contains(45, 30, 20, 60, 45)))
                    .andExpect(jsonPath("$[?(@.activa == false)]").isEmpty())
                    .andExpect(jsonPath("$[?(@.reservableOnline == false)]").isEmpty());
        }
    }

    @Test
    void altaValidaDevuelve201ActivaYAudita() throws Exception {
        Clinica c = nuevoConsultorio();

        crear(c.odontologo(), body("Blanqueamiento", 90, false, null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nombre").value("Blanqueamiento"))
                .andExpect(jsonPath("$.duracionMin").value(90))
                .andExpect(jsonPath("$.reservableOnline").value(false))
                .andExpect(jsonPath("$.activa").value(true));

        UUID id = idDe(c, "Blanqueamiento");
        assertThat(jdbc.queryForMap("select usuario_id, entidad_id from auditoria where accion = 'PRESTACION_CREADA' and consultorio_id = ?", c.id()))
                .containsEntry("usuario_id", c.odontologo().usuarioId()).containsEntry("entidad_id", id);
    }

    @Test
    void recepcionNoPuedeCrearEditarNiDesactivar() throws Exception {
        Clinica c = nuevoConsultorio();
        UUID consulta = idDe(c, "Consulta");

        crear(c.recepcion(), body("Nueva", 30, true, null)).andExpect(status().isForbidden());
        editar(c.recepcion(), consulta, body("Consulta", 30, true, true)).andExpect(status().isForbidden());
        mvc.perform(delete("/api/prestaciones/" + consulta).with(como(c.recepcion()))).andExpect(status().isForbidden());

        assertThat(cuantas(c)).isEqualTo(5);
        assertThat(contar("select count(*) from prestacion where id = ? and activa", consulta)).isEqualTo(1);
    }

    @Test
    void edicionReactivaUnaPrestacionInactivaYAudita() throws Exception {
        Clinica c = nuevoConsultorio();
        UUID control = idDe(c, "Control");
        jdbc.update("update prestacion set activa = false where id = ?", control);

        editar(c.odontologo(), control, body("Control", 25, true, true))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activa").value(true))
                .andExpect(jsonPath("$.duracionMin").value(25));

        assertThat(jdbc.queryForMap("select activa, duracion_min from prestacion where id = ?", control))
                .containsEntry("activa", true).containsEntry("duracion_min", 25);
        Map<String, Object> fila = jdbc.queryForMap("select datos::text as datos from auditoria where accion = 'PRESTACION_ACTUALIZADA' and entidad_id = ?", control);
        assertThat((String) fila.get("datos")).contains("\"duracionMin\": 20").contains("\"activa\": false"); // estado previo
    }

    @Test
    void editarSinActivaConservaElEstadoActual() throws Exception {
        Clinica c = nuevoConsultorio();
        UUID control = idDe(c, "Control");
        jdbc.update("update prestacion set activa = false where id = ?", control);

        editar(c.odontologo(), control, body("Control", 20, true, null)).andExpect(status().isOk()).andExpect(jsonPath("$.activa").value(false));
    }

    @Test
    void duracionesInvalidasResponden400ConElCampo() throws Exception {
        Clinica c = nuevoConsultorio();

        for (int invalida : new int[] { 32, 485, 4, 0, 481 }) {
            crear(c.odontologo(), body("Prueba " + invalida, invalida, true, null))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[*].field").value(hasItem("duracionMin")));
        }
        assertThat(cuantas(c)).isEqualTo(5);
    }

    @Test
    void duracionesEnLosLimitesSeAceptan() throws Exception {
        Clinica c = nuevoConsultorio();

        crear(c.odontologo(), body("Mínima", 5, true, null)).andExpect(status().isCreated());
        crear(c.odontologo(), body("Máxima", 480, true, null)).andExpect(status().isCreated());
    }

    @Test
    void nombreVacioOMuyLargoResponde400() throws Exception {
        Clinica c = nuevoConsultorio();

        crear(c.odontologo(), body("   ", 30, true, null)).andExpect(status().isBadRequest());
        crear(c.odontologo(), body("x".repeat(81), 30, true, null)).andExpect(status().isBadRequest());
        crear(c.odontologo(), body("x".repeat(80), 30, true, null)).andExpect(status().isCreated());
    }

    @Test
    void nombreRepetidoResponde409PeroEnOtroConsultorioSePermite() throws Exception {
        Clinica a = nuevoConsultorio();
        Clinica b = nuevoConsultorio();
        crear(b.odontologo(), body("Blanqueamiento", 90, false, null)).andExpect(status().isCreated());

        crear(a.odontologo(), body("Consulta", 30, true, null))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        crear(a.odontologo(), body("Blanqueamiento", 90, false, null)).andExpect(status().isCreated());

        assertThat(cuantas(a)).isEqualTo(6);
    }

    @Test
    void renombrarAUnNombreExistenteEs409PeroConservarElPropioNo() throws Exception {
        Clinica c = nuevoConsultorio();
        UUID control = idDe(c, "Control");

        editar(c.odontologo(), control, body("Consulta", 20, true, true)).andExpect(status().isConflict());
        editar(c.odontologo(), control, body("Control", 20, false, true)).andExpect(status().isOk());

        assertThat(jdbc.queryForObject("select nombre from prestacion where id = ?", String.class, control)).isEqualTo("Control");
    }

    @Test
    void deleteDesactivaYSigueListada() throws Exception {
        Clinica c = nuevoConsultorio();
        UUID control = idDe(c, "Control");

        mvc.perform(delete("/api/prestaciones/" + control).with(como(c.odontologo()))).andExpect(status().isNoContent());

        mvc.perform(get("/api/prestaciones").with(como(c.odontologo())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.nombre == 'Control')].activa").value(contains(false)));
        assertThat(cuantas(c)).isEqualTo(5);
        assertThat(contar("select count(*) from auditoria where accion = 'PRESTACION_DESACTIVADA' and entidad_id = ?", control)).isEqualTo(1);
    }

    @Test
    void prestacionAjenaSeComportaComoInexistente() throws Exception {
        Clinica a = nuevoConsultorio();
        Clinica b = nuevoConsultorio();
        UUID deB = idDe(b, "Consulta");

        editar(a.odontologo(), deB, body("Hackeada", 30, true, true)).andExpect(status().isNotFound());
        mvc.perform(delete("/api/prestaciones/" + deB).with(como(a.odontologo()))).andExpect(status().isNotFound());
        mvc.perform(delete("/api/prestaciones/" + UUID.randomUUID()).with(como(a.odontologo()))).andExpect(status().isNotFound());

        assertThat(jdbc.queryForMap("select nombre, activa from prestacion where id = ?", deB))
                .containsEntry("nombre", "Consulta").containsEntry("activa", true);
    }
}
