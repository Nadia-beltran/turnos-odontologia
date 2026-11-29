package ar.turnos.consultorio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import ar.turnos.auth.UsuarioSesion;
import tools.jackson.databind.json.JsonMapper;

/** Specs schedule-blocks: alta con hora local, turnos afectados, listado ordenado, baja y aislamiento. */
class BloqueoApiIntegrationTest extends AbstractConfiguracionApiTest {

    @Autowired
    JsonMapper mapper;

    private static String body(String inicio, String fin, String tipo, String motivo) {
        return "{\"inicio\":\"" + inicio + "\",\"fin\":\"" + fin + "\",\"tipo\":\"" + tipo + "\""
                + (motivo == null ? "" : ",\"motivo\":\"" + motivo + "\"") + "}";
    }

    private ResultActions crear(UsuarioSesion quien, String json) throws Exception {
        return mvc.perform(post("/api/bloqueos").with(como(quien)).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private int cuantos(Clinica c) {
        return contar("select count(*) from bloqueo where consultorio_id = ?", c.id());
    }

    private UUID crearYObtenerId(UsuarioSesion quien, String json) throws Exception {
        MvcResult r = crear(quien, json).andExpect(status().isCreated()).andReturn();
        return UUID.fromString(mapper.readTree(r.getResponse().getContentAsString()).get("bloqueo").get("id").asString());
    }

    @Test
    void feriadoDeUnDiaSeGuardaEnUtcConElCreadorYAudita() throws Exception {
        Clinica c = nuevoConsultorio();

        crear(c.odontologo(), body("2026-12-25T00:00", "2026-12-26T00:00", "FERIADO", "Navidad"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.bloqueo.tipo").value("FERIADO"))
                .andExpect(jsonPath("$.bloqueo.motivo").value("Navidad"))
                .andExpect(jsonPath("$.bloqueo.inicio").value(startsWith("2026-12-25T00:00")))
                .andExpect(jsonPath("$.bloqueo.inicio").value(endsWith("-03:00")))
                .andExpect(jsonPath("$.turnosAfectados", hasSize(0)));

        Map<String, Object> fila = jdbc.queryForMap("select to_char(inicio at time zone 'UTC', 'YYYY-MM-DD\"T\"HH24:MI\"Z\"') as inicio, "
                + "creado_por, id from bloqueo where consultorio_id = ?", c.id());
        assertThat(fila).containsEntry("inicio", "2026-12-25T03:00Z").containsEntry("creado_por", c.odontologo().usuarioId());
        assertThat(contar("select count(*) from auditoria where accion = 'BLOQUEO_CREADO' and entidad_id = ?", fila.get("id"))).isEqualTo(1);
    }

    @Test
    void recepcionTambienCreaYQuedaComoCreador() throws Exception {
        Clinica c = nuevoConsultorio();

        crear(c.recepcion(), body("2026-07-01T09:00", "2026-07-01T13:00", "OTRO", null)).andExpect(status().isCreated());

        assertThat(jdbc.queryForObject("select creado_por from bloqueo where consultorio_id = ?", UUID.class, c.id()))
                .isEqualTo(c.recepcion().usuarioId());
    }

    @Test
    void finIgualOAnteriorAlInicioResponde400SinCrearNada() throws Exception {
        Clinica c = nuevoConsultorio();

        crear(c.odontologo(), body("2026-12-25T10:00", "2026-12-25T10:00", "OTRO", null)).andExpect(status().isBadRequest());
        crear(c.odontologo(), body("2026-12-25T10:00", "2026-12-25T09:00", "OTRO", null)).andExpect(status().isBadRequest());

        assertThat(cuantos(c)).isZero();
    }

    @Test
    void tipoDesconocidoYMotivoLargoResponden400() throws Exception {
        Clinica c = nuevoConsultorio();

        crear(c.odontologo(), body("2026-12-25T00:00", "2026-12-26T00:00", "LICENCIA", null)).andExpect(status().isBadRequest());
        crear(c.odontologo(), body("2026-12-25T00:00", "2026-12-26T00:00", "OTRO", "x".repeat(121))).andExpect(status().isBadRequest());
        crear(c.odontologo(), body("2026-12-25T00:00", "2026-12-26T00:00", "OTRO", "x".repeat(120))).andExpect(status().isCreated());
        crear(c.odontologo(), "{\"tipo\":\"OTRO\"}").andExpect(status().isBadRequest());

        assertThat(cuantos(c)).isEqualTo(1);
    }

    @Test
    void listadoOrdenadoPorInicioConOffsetDeLaZonaYSinBloqueosAjenos() throws Exception {
        Clinica a = nuevoConsultorio();
        Clinica b = nuevoConsultorio();
        crear(a.odontologo(), body("2026-12-25T00:00", "2026-12-26T00:00", "FERIADO", "Segundo")).andExpect(status().isCreated());
        crear(a.odontologo(), body("2026-01-05T00:00", "2026-01-20T00:00", "VACACIONES", "Primero")).andExpect(status().isCreated());
        crear(b.odontologo(), body("2026-03-01T00:00", "2026-03-02T00:00", "OTRO", "Ajeno")).andExpect(status().isCreated());

        mvc.perform(get("/api/bloqueos").with(como(a.recepcion())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].motivo").value(contains("Primero", "Segundo")))
                .andExpect(jsonPath("$[0].inicio").value(endsWith("-03:00")))
                .andExpect(jsonPath("$[1].fin").value(endsWith("-03:00")));
    }

    @Test
    void recepcionEliminaUnBloqueoPropioYQuedaAuditado() throws Exception {
        Clinica c = nuevoConsultorio();
        UUID id = crearYObtenerId(c.odontologo(), body("2026-12-25T00:00", "2026-12-26T00:00", "FERIADO", "Navidad"));

        mvc.perform(delete("/api/bloqueos/" + id).with(como(c.recepcion()))).andExpect(status().isNoContent());

        assertThat(cuantos(c)).isZero();
        Map<String, Object> fila = jdbc.queryForMap("select usuario_id, datos::text as datos from auditoria where accion = 'BLOQUEO_ELIMINADO' and entidad_id = ?", id);
        assertThat(fila).containsEntry("usuario_id", c.recepcion().usuarioId());
        assertThat((String) fila.get("datos")).contains("Navidad");
        mvc.perform(get("/api/bloqueos").with(como(c.odontologo()))).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void eliminarUnBloqueoAjenoOInexistenteResponde404SinBorrar() throws Exception {
        Clinica a = nuevoConsultorio();
        Clinica b = nuevoConsultorio();
        UUID deB = crearYObtenerId(b.odontologo(), body("2026-12-25T00:00", "2026-12-26T00:00", "FERIADO", null));

        mvc.perform(delete("/api/bloqueos/" + deB).with(como(a.odontologo()))).andExpect(status().isNotFound());
        mvc.perform(delete("/api/bloqueos/" + UUID.randomUUID()).with(como(a.odontologo()))).andExpect(status().isNotFound());

        assertThat(cuantos(b)).isEqualTo(1);
    }

    @Test
    void sinSesionResponde401() throws Exception {
        mvc.perform(get("/api/bloqueos")).andExpect(status().isUnauthorized());
    }
}
