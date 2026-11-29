package ar.turnos.reportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import ar.turnos.consultorio.AbstractConfiguracionApiTest;

/**
 * Spec clinic-reports. Los datos van en 2030 (zona del consultorio: Buenos Aires, UTC-3) para no cruzarse con la
 * auditoría que deja el registro por la API en la fecha real.
 */
class ReportesApiIntegrationTest extends AbstractConfiguracionApiTest {

    private UUID paciente(Clinica c, String dni) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into paciente (id, consultorio_id, dni, nombre, apellido, email, telefono) values (?, ?, ?, 'Paciente', 'Ficticio', ?, '+54 11 0000-0001')",
                id, c.id(), dni, "paciente." + dni + "@example.com");
        return id;
    }

    private UUID turno(Clinica c, UUID paciente, String inicioUtc, String estado, String canceladoPor) {
        UUID id = UUID.randomUUID();
        Instant inicio = Instant.parse(inicioUtc);
        jdbc.update("insert into turno (id, consultorio_id, sillon_id, paciente_id, prestacion_id, inicio, fin, estado, origen, cancelado_por, cancelado_at) "
                + "values (?, ?, (select id from sillon where consultorio_id = ?), ?, "
                + "(select id from prestacion where consultorio_id = ? and nombre = 'Consulta'), ?, ?, ?, 'CONSULTORIO', ?, ?)",
                id, c.id(), c.id(), paciente, c.id(), Timestamp.from(inicio), Timestamp.from(inicio.plusSeconds(1800)), estado,
                canceladoPor, canceladoPor == null ? null : Timestamp.from(inicio.minusSeconds(86400)));
        return id;
    }

    private void oferta(Clinica c, UUID liberado, UUID asignado) {
        jdbc.update("insert into oferta_hueco (id, consultorio_id, sillon_id, turno_liberado_id, prestacion_id, inicio, fin, estado, turno_asignado_id, expira_at) "
                + "select ?, t.consultorio_id, t.sillon_id, t.id, t.prestacion_id, t.inicio, t.fin, ?, ?, t.inicio from turno t where t.id = ?",
                UUID.randomUUID(), asignado == null ? "EXPIRADA" : "TOMADA", asignado, liberado);
    }

    private void auditoria(Clinica c, String accion, String fechaUtc) {
        jdbc.update("insert into auditoria (consultorio_id, usuario_id, actor_tipo, accion, created_at) values (?, ?, 'USUARIO', ?, ?)",
                c.id(), c.odontologo().usuarioId(), accion, Timestamp.from(Instant.parse(fechaUtc)));
    }

    @Test
    void reporteDeAusentismoConDatosDePrueba() throws Exception {
        Clinica a = nuevoConsultorio();
        Clinica b = nuevoConsultorio();
        UUID p = paciente(a, "30111222");
        turno(a, p, "2030-03-04T13:00:00Z", "ATENDIDO", null);
        turno(a, p, "2030-03-05T13:00:00Z", "ATENDIDO", null);
        turno(a, p, "2030-03-06T13:00:00Z", "ATENDIDO", null);
        turno(a, p, "2030-03-07T13:00:00Z", "AUSENTE", null);
        UUID liberado1 = turno(a, p, "2030-03-08T13:00:00Z", "CANCELADO", "PACIENTE");
        UUID liberado2 = turno(a, p, "2030-03-09T13:00:00Z", "CANCELADO", "PACIENTE");
        turno(a, p, "2030-03-10T13:00:00Z", "CANCELADO", "CONSULTORIO");
        turno(a, p, "2030-03-11T13:00:00Z", "RESERVADO", null);
        UUID reasignado = turno(a, paciente(a, "30111223"), "2030-03-08T13:00:00Z", "ATENDIDO", null);
        oferta(a, liberado1, reasignado);
        oferta(a, liberado2, null);
        // 2030-02-28 23:30 en Buenos Aires: fuera de marzo aunque en UTC ya sea 1 de marzo.
        turno(a, p, "2030-03-01T02:30:00Z", "AUSENTE", null);
        turno(b, paciente(b, "30111222"), "2030-03-07T13:00:00Z", "AUSENTE", null);

        mvc.perform(get("/api/reportes/ausentismo?desde=2030-03-01&hasta=2030-03-31").with(como(a.odontologo())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.atendidos").value(4))
                .andExpect(jsonPath("$.ausentes").value(1))
                .andExpect(jsonPath("$.tasaAusentismo").value(0.2))
                .andExpect(jsonPath("$.cancelados.paciente").value(2))
                .andExpect(jsonPath("$.cancelados.consultorio").value(1))
                .andExpect(jsonPath("$.cancelados.sistema").value(0))
                .andExpect(jsonPath("$.liberados").value(2))
                .andExpect(jsonPath("$.reasignados").value(1));
    }

    @Test
    void reporteSinTurnosVencidosTieneTasaNula() throws Exception {
        Clinica a = nuevoConsultorio();

        mvc.perform(get("/api/reportes/ausentismo?desde=2030-03-01&hasta=2030-03-31").with(como(a.odontologo())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tasaAusentismo").isEmpty())
                .andExpect(jsonPath("$.atendidos").value(0));
    }

    @Test
    void rangoInvalidoEs400() throws Exception {
        Clinica a = nuevoConsultorio();

        mvc.perform(get("/api/reportes/ausentismo?desde=2030-03-31&hasta=2030-03-01").with(como(a.odontologo())))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/auditoria?desde=2030-01-01&hasta=2030-06-30").with(como(a.odontologo())))
                .andExpect(status().isBadRequest());
    }

    @Test
    void auditoriaSoloDelConsultorioOrdenadaYConEmail() throws Exception {
        Clinica a = nuevoConsultorio();
        Clinica b = nuevoConsultorio();
        auditoria(a, "PRUEBA_VIEJA", "2030-03-02T12:00:00Z");
        auditoria(a, "PRUEBA_NUEVA", "2030-03-20T12:00:00Z");
        auditoria(a, "PRUEBA_FUERA", "2030-04-01T12:00:00Z");
        auditoria(b, "PRUEBA_AJENA", "2030-03-10T12:00:00Z");

        mvc.perform(get("/api/auditoria?desde=2030-03-01&hasta=2030-03-31").with(como(a.odontologo())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].accion").value("PRUEBA_NUEVA"))
                .andExpect(jsonPath("$[0].usuarioEmail").value(a.email()))
                .andExpect(jsonPath("$[0].actorTipo").value("USUARIO"))
                .andExpect(jsonPath("$[1].accion").value("PRUEBA_VIEJA"));
    }

    @Test
    void exportacionConLosCincoArchivosSoloDelConsultorioYAuditada() throws Exception {
        Clinica a = nuevoConsultorio();
        Clinica b = nuevoConsultorio();
        UUID pa = paciente(a, "30111222");
        UUID pb = paciente(b, "40111222");
        turno(a, pa, "2030-03-04T13:00:00Z", "ATENDIDO", null);
        turno(b, pb, "2030-03-04T13:00:00Z", "ATENDIDO", null);
        fichaPorApi(a, pa, "TEXTO-A");
        fichaPorApi(b, pb, "TEXTO-B");

        byte[] zip = mvc.perform(get("/api/exportacion").with(como(a.odontologo())))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/zip"))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.startsWith("attachment")))
                .andReturn().getResponse().getContentAsByteArray();

        Map<String, String> archivos = descomprimir(zip);
        assertThat(archivos).containsOnlyKeys("pacientes.json", "turnos.json", "odontograma.json", "evoluciones.json",
                "auditoria.json");
        assertThat(archivos.get("pacientes.json")).contains(pa.toString(), "30111222").doesNotContain(pb.toString(), "40111222");
        assertThat(archivos.get("turnos.json")).contains(pa.toString()).doesNotContain(pb.toString());
        assertThat(archivos.get("odontograma.json")).contains(pa.toString()).doesNotContain(pb.toString());
        assertThat(archivos.get("evoluciones.json")).contains("TEXTO-A").doesNotContain("TEXTO-B");
        assertThat(archivos.get("auditoria.json")).contains(a.id().toString()).doesNotContain(b.id().toString());
        assertThat(contar("select count(*) from auditoria where consultorio_id = ? and accion = 'EXPORTACION'", a.id())).isEqualTo(1);
        assertThat(jdbc.queryForObject("select datos::text from auditoria where consultorio_id = ? and accion = 'EXPORTACION'",
                String.class, a.id())).doesNotContain("30111222", "TEXTO-A");
    }

    @Test
    void exportacionConElConsultorioSuspendido() throws Exception {
        Clinica a = nuevoConsultorio();
        jdbc.update("update consultorio set estado = 'SUSPENDIDO' where id = ?", a.id());

        mvc.perform(get("/api/exportacion").with(como(a.odontologo()))).andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = { "/api/reportes/ausentismo?desde=2030-03-01&hasta=2030-03-31",
            "/api/auditoria?desde=2030-03-01&hasta=2030-03-31", "/api/exportacion" })
    void soloElOdontologo(String url) throws Exception {
        Clinica a = nuevoConsultorio();

        mvc.perform(get(url)).andExpect(status().isUnauthorized());
        mvc.perform(get(url).with(como(a.recepcion()))).andExpect(status().isForbidden());
        assertThat(contar("select count(*) from auditoria where consultorio_id = ? and accion = 'EXPORTACION'", a.id())).isZero();
    }

    private void fichaPorApi(Clinica c, UUID paciente, String texto) throws Exception {
        mvc.perform(post("/api/pacientes/" + paciente + "/odontograma/registros").with(como(c.odontologo()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"pieza\":11,\"cara\":\"OCLUSAL\",\"estado\":\"CARIES\",\"situacion\":\"EXISTENTE\"}"))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/pacientes/" + paciente + "/evoluciones").with(como(c.odontologo()))
                .contentType(MediaType.APPLICATION_JSON).content("{\"texto\":\"" + texto + "\"}"))
                .andExpect(status().isCreated());
    }

    private static Map<String, String> descomprimir(byte[] zip) throws Exception {
        Map<String, String> archivos = new HashMap<>();
        try (var in = new ZipInputStream(new ByteArrayInputStream(zip))) {
            for (ZipEntry e; (e = in.getNextEntry()) != null;) {
                archivos.put(e.getName(), new String(in.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        return archivos;
    }
}
