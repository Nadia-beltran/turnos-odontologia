package ar.turnos.listaespera;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Spec waitlist: consulta y aceptación de ofertas por la API real, sin sesión. Ahora = 2026-12-01 12:00Z. El horario ofertado es
 * el jueves 2026-12-03 de 13:00Z a 13:30Z (10:00 en Buenos Aires) y la oferta vence a las 12:00Z de ese día.
 */
class OfertaPublicaApiIntegrationTest extends AbstractListaEsperaTest {

    // tokens únicos por test: la base se comparte entre tests y token_hash es UNIQUE
    private final String sufijo = UUID.randomUUID().toString().substring(0, 8);
    private final String ta = "token-a-" + sufijo;
    private final String tb = "token-b-" + sufijo;

    static final Instant INICIO = Instant.parse("2026-12-03T13:00:00Z");

    /** Una oferta con dos destinatarios, A y B, con tokens conocidos {@code ta} y {@code tb}. */
    private record Caso(UUID oferta, UUID inscripcionA, UUID inscripcionB, UUID pacienteA) {
    }

    private Caso caso(String estadoOferta, Instant expira) {
        UUID liberado = turno(a, a.paciente(), INICIO, "CANCELADO", false);
        UUID oferta = oferta(a, liberado, INICIO, estadoOferta, expira);
        UUID pacienteA = paciente(a.consultorio(), dniNuevo());
        UUID insA = inscripcion(a.consultorio(), pacienteA, "2026-12-01", "2026-12-10");
        UUID insB = inscripcion(a.consultorio(), paciente(a.consultorio(), dniNuevo()), "2026-12-01", "2026-12-10");
        envioConToken(a.consultorio(), oferta, insA, ta);
        envioConToken(a.consultorio(), oferta, insB, tb);
        return new Caso(oferta, insA, insB, pacienteA);
    }

    private Caso abierto() {
        return caso("ABIERTA", Instant.parse("2026-12-03T12:00:00Z"));
    }

    private ResultActions aceptar(String token) throws Exception {
        return mvc.perform(post("/api/public/ofertas/" + token + "/aceptar"));
    }

    private String estadoOferta(UUID oferta) {
        return jdbc.queryForObject("select estado from oferta_hueco where id = ?", String.class, oferta);
    }

    private String estadoInscripcion(UUID id) {
        return jdbc.queryForObject("select estado from inscripcion_espera where id = ?", String.class, id);
    }

    private int turnosActivosEnElHorario() {
        return contar("select count(*) from turno where consultorio_id = ? and inicio = ? and estado not in ('CANCELADO','REPROGRAMADO')",
                a.consultorio(), java.sql.Timestamp.from(INICIO));
    }

    // --- Consulta ---

    @Test
    void consultaDeUnaOfertaAbierta() throws Exception {
        abierto();
        mvc.perform(get("/api/public/ofertas/" + ta)).andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("ABIERTA"))
                .andExpect(jsonPath("$.inicio").value("2026-12-03T10:00:00-03:00")).andExpect(jsonPath("$.fin").value("2026-12-03T10:30:00-03:00"))
                .andExpect(jsonPath("$.prestacion").value("Consulta")).andExpect(jsonPath("$.consultorio.nombre").value("Consultorio de prueba"))
                .andExpect(content().string(not(containsString("dni")))).andExpect(content().string(not(containsString("token"))));
    }

    @Test
    void consultaDeUnaOfertaTomadaPorOtro() throws Exception {
        Caso c = caso("TOMADA", Instant.parse("2026-12-03T12:00:00Z"));
        assertThat(c.oferta()).isNotNull();
        mvc.perform(get("/api/public/ofertas/" + tb)).andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("TOMADA"));
    }

    @Test
    void consultaConTokenDesconocidoEs404() throws Exception {
        mvc.perform(get("/api/public/ofertas/no-existe")).andExpect(status().isNotFound());
    }

    // --- Aceptación ---

    @Test
    void elPrimeroQueAceptaSeQuedaConElTurno() throws Exception {
        Caso c = abierto();

        aceptar(ta).andExpect(status().isOk()).andExpect(jsonPath("$.inicio").value("2026-12-03T10:00:00-03:00"))
                .andExpect(jsonPath("$.prestacion").value("Consulta")).andExpect(content().string(not(containsString("token"))));

        var turno = jdbc.queryForMap("select * from turno where consultorio_id = ? and paciente_id = ?", a.consultorio(), c.pacienteA());
        assertThat(turno.get("origen")).isEqualTo("LISTA_ESPERA");
        assertThat(turno.get("estado")).isEqualTo("CONFIRMADO");
        assertThat(estadoOferta(c.oferta())).isEqualTo("TOMADA");
        assertThat(jdbc.queryForObject("select turno_asignado_id from oferta_hueco where id = ?", UUID.class, c.oferta())).isEqualTo(turno.get("id"));
        assertThat(estadoInscripcion(c.inscripcionA())).isEqualTo("ASIGNADA");
        assertThat(estadoInscripcion(c.inscripcionB())).isEqualTo("ACTIVA");
        assertThat(contar("select count(*) from notificacion where consultorio_id = ? and tipo = 'RESERVA_CONFIRMADA'", a.consultorio())).isEqualTo(1);
        assertThat(auditorias("OFERTA_TOMADA", c.oferta())).isEqualTo(1);
        assertThat(contar("select count(*) from oferta_envio where token_hash = ? and aceptado_at is not null",
                ar.turnos.auth.TokenCuentaService.hash(ta))).isEqualTo(1);
    }

    @Test
    void ofertaYaTomadaEs409TambienParaElMismoDestinatario() throws Exception {
        abierto();
        aceptar(ta).andExpect(status().isOk());

        aceptar(tb).andExpect(status().isConflict()).andExpect(jsonPath("$.type").value("/problems/oferta-tomada"));
        aceptar(ta).andExpect(status().isConflict()).andExpect(jsonPath("$.type").value("/problems/oferta-tomada"));

        assertThat(turnosActivosEnElHorario()).isEqualTo(1);
    }

    @Test
    void ofertaExpiradaEs410() throws Exception {
        Caso c = caso("EXPIRADA", Instant.parse("2026-12-03T12:00:00Z"));

        aceptar(ta).andExpect(status().isGone()).andExpect(jsonPath("$.type").value("/problems/oferta-expirada"));

        assertThat(turnosActivosEnElHorario()).isZero();
        assertThat(estadoInscripcion(c.inscripcionA())).isEqualTo("ACTIVA");
    }

    @Test
    void ofertaAbiertaYaVencidaEs410SinEsperarAlTick() throws Exception {
        caso("ABIERTA", Instant.parse("2026-12-01T12:00:00Z"));

        aceptar(ta).andExpect(status().isGone()).andExpect(jsonPath("$.type").value("/problems/oferta-expirada"));

        assertThat(turnosActivosEnElHorario()).isZero();
    }

    @Test
    void inscripcionCanceladaDespuesDelEnvioEs410() throws Exception {
        Caso c = abierto();
        jdbc.update("update inscripcion_espera set estado = 'CANCELADA' where id = ?", c.inscripcionA());

        aceptar(ta).andExpect(status().isGone()).andExpect(jsonPath("$.type").value("/problems/oferta-expirada"));

        assertThat(turnosActivosEnElHorario()).isZero();
        assertThat(estadoOferta(c.oferta())).isEqualTo("ABIERTA");
    }

    @Test
    void horarioOcupadoPorUnaReservaOnlineEs409YAnulaLaOferta() throws Exception {
        Caso c = abierto();
        turno(a, paciente(a.consultorio(), dniNuevo()), INICIO, "RESERVADO", false);

        aceptar(ta).andExpect(status().isConflict()).andExpect(jsonPath("$.type").value("/problems/oferta-tomada"));

        assertThat(turnosActivosEnElHorario()).isEqualTo(1);
        assertThat(estadoOferta(c.oferta())).isEqualTo("ANULADA");
        assertThat(auditorias("OFERTA_ANULADA", c.oferta())).isEqualTo(1);
        assertThat(estadoInscripcion(c.inscripcionA())).isEqualTo("ACTIVA");
    }

    @Test
    void usaLaPrestacionDeLaInscripcion() throws Exception {
        Caso c = abierto();
        UUID corta = prestacion(a.consultorio(), "Control corto", 15);
        jdbc.update("update inscripcion_espera set prestacion_id = ? where id = ?", corta, c.inscripcionA());

        aceptar(ta).andExpect(status().isOk()).andExpect(jsonPath("$.prestacion").value("Control corto"))
                .andExpect(jsonPath("$.fin").value("2026-12-03T10:15:00-03:00"));

        var turno = jdbc.queryForMap("select * from turno where consultorio_id = ? and paciente_id = ?", a.consultorio(), c.pacienteA());
        assertThat(turno.get("prestacion_id")).isEqualTo(corta);
        assertThat(((java.sql.Timestamp) turno.get("inicio")).toInstant()).isEqualTo(INICIO);
        assertThat(((java.sql.Timestamp) turno.get("fin")).toInstant()).isEqualTo(INICIO.plusSeconds(900));
    }

    @Test
    void aceptarConTokenDesconocidoEs404() throws Exception {
        aceptar("no-existe").andExpect(status().isNotFound());
    }
}
