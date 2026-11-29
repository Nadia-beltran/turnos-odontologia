package ar.turnos.listaespera;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/** Spec waitlist: inscripción y baja públicas por la API real, sin sesión. Reloj: 2026-12-01 09:00 en Buenos Aires. */
class InscripcionPublicaApiIntegrationTest extends AbstractListaEsperaTest {

    private ResultActions inscribir(String dni, String apellido, String email, String desde, String hasta, UUID prestacion) throws Exception {
        return mvc.perform(post("/api/public/c/" + slug(a.consultorio()) + "/lista-espera").contentType(MediaType.APPLICATION_JSON)
                .content("{\"prestacionId\":" + (prestacion == null ? "null" : "\"" + prestacion + "\"") + ",\"fechaDesde\":\"" + desde
                        + "\",\"fechaHasta\":\"" + hasta + "\",\"nombre\":\"Paciente\",\"apellido\":\"" + apellido + "\",\"dni\":\""
                        + dni + "\",\"email\":\"" + email + "\",\"telefono\":\"+54 11 4444-0000\"}"));
    }

    private ResultActions inscribir(String dni) throws Exception {
        return inscribir(dni, "Ficticio", "p" + dni + "@example.com", "2026-12-02", "2026-12-20", null);
    }

    private int inscripciones(String estado) {
        return contar("select count(*) from inscripcion_espera where consultorio_id = ? and estado = ?", a.consultorio(), estado);
    }

    private int emails() {
        return contar("select count(*) from notificacion where consultorio_id = ? and tipo = 'INSCRIPCION_ESPERA'", a.consultorio());
    }

    @Test
    void inscripcionValida() throws Exception {
        String r = inscribir("30111222").andExpect(status().isCreated()).andExpect(jsonPath("$.fechaDesde").value("2026-12-02"))
                .andExpect(jsonPath("$.fechaHasta").value("2026-12-20")).andExpect(jsonPath("$.prestacionId").doesNotExist())
                .andExpect(content().string(not(containsString("30111222")))).andExpect(jsonPath("$.consultorioId").doesNotExist())
                .andReturn().getResponse().getContentAsString();

        UUID id = UUID.fromString(r.replaceAll(".*\"id\":\"([^\"]+)\".*", "$1"));
        assertThat(inscripciones("ACTIVA")).isEqualTo(1);
        assertThat(emails()).isEqualTo(1);
        assertThat(auditorias("INSCRIPCION_ESPERA_CREADA", id)).isEqualTo(1);
        assertThat(contar("select count(*) from inscripcion_espera where token_baja_hash ~ '^[0-9a-f]{64}$'")).isPositive();
    }

    @Test
    void conPrestacionReservable() throws Exception {
        inscribir("30111222", "Ficticio", "p@example.com", "2026-12-02", "2026-12-20", a.consulta())
                .andExpect(status().isCreated()).andExpect(jsonPath("$.prestacionId").value(a.consulta().toString()));
    }

    @Test
    void yaTieneUnaInscripcionActiva() throws Exception {
        inscribir("30111222").andExpect(status().isCreated());

        inscribir("30111222").andExpect(status().isConflict()).andExpect(jsonPath("$.type").value("/problems/inscripcion-activa"));

        assertThat(inscripciones("ACTIVA")).isEqualTo(1);
        assertThat(emails()).isEqualTo(1);
    }

    @Test
    void dosInscripcionesSimultaneasDelMismoPaciente() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int i = 0; i < 5; i++) {
                String dni = "3022200" + i;
                CountDownLatch largada = new CountDownLatch(1);
                List<Future<Integer>> resultados = List.of(1, 2).stream().map(n -> pool.submit(() -> {
                    largada.await();
                    return inscribir(dni).andReturn().getResponse().getStatus();
                })).toList();
                largada.countDown();
                List<Integer> estados = List.of(resultados.get(0).get(), resultados.get(1).get());

                assertThat(estados).containsExactlyInAnyOrder(201, 409);
            }
        } finally {
            pool.shutdownNow();
        }
        assertThat(inscripciones("ACTIVA")).isEqualTo(5);
    }

    @Test
    void rangoFueraDelHorizonte() throws Exception {
        inscribir("30111222", "Ficticio", "p@example.com", "2026-12-02", "2027-02-15", null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("fechaHasta"));
        assertThat(inscripciones("ACTIVA")).isZero();
    }

    @Test
    void rangoInvertidoOEnElPasado() throws Exception {
        inscribir("30111222", "Ficticio", "p@example.com", "2026-12-10", "2026-12-05", null).andExpect(status().isBadRequest());
        inscribir("30111222", "Ficticio", "p@example.com", "2026-11-30", "2026-12-05", null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("fechaDesde"));
        assertThat(inscripciones("ACTIVA")).isZero();
    }

    @Test
    void prestacionNoReservableOAjenaEs404() throws Exception {
        jdbc.update("update prestacion set reservable_online = false where id = ?", a.consulta());
        inscribir("30111222", "Ficticio", "p@example.com", "2026-12-02", "2026-12-20", a.consulta()).andExpect(status().isNotFound());
        inscribir("30111222", "Ficticio", "p@example.com", "2026-12-02", "2026-12-20", b.consulta()).andExpect(status().isNotFound());
        assertThat(inscripciones("ACTIVA")).isZero();
    }

    @Test
    void dniInvalidoEs400() throws Exception {
        inscribir("12", "Ficticio", "p@example.com", "2026-12-02", "2026-12-20", null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("dni"));
    }

    @Test
    void mismoApellidoReusaYActualizaElContacto() throws Exception {
        UUID existente = paciente(a.consultorio(), "30111222", "Ficticio");

        inscribir("30111222", "ficticio", "nuevo@example.com", "2026-12-02", "2026-12-20", null).andExpect(status().isCreated());

        assertThat(jdbc.queryForObject("select paciente_id from inscripcion_espera where consultorio_id = ?", UUID.class, a.consultorio()))
                .isEqualTo(existente);
        assertThat(jdbc.queryForObject("select email from paciente where id = ?", String.class, existente)).isEqualTo("nuevo@example.com");
    }

    @Test
    void otroApellidoEs422YNoCambiaAlPaciente() throws Exception {
        UUID existente = paciente(a.consultorio(), "30111222", "Ficticio");

        inscribir("30111222", "Otro", "nuevo@example.com", "2026-12-02", "2026-12-20", null).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.type").value("/problems/contactar-consultorio"));

        assertThat(jdbc.queryForObject("select email from paciente where id = ?", String.class, existente))
                .isEqualTo("paciente.30111222@example.com");
        assertThat(inscripciones("ACTIVA")).isZero();
    }

    @Test
    void reinscripcionTrasLaBaja() throws Exception {
        inscribir("30111222").andExpect(status().isCreated());
        mvc.perform(post("/api/public/lista-espera/baja/" + tokenBajaDelEmail(a.consultorio()))).andExpect(status().isNoContent());

        inscribir("30111222").andExpect(status().isCreated());

        assertThat(inscripciones("ACTIVA")).isEqualTo(1);
        assertThat(inscripciones("CANCELADA")).isEqualTo(1);
    }

    @Test
    void bajaConElTokenDeLaInscripcion() throws Exception {
        inscribir("30111222").andExpect(status().isCreated());
        UUID id = jdbc.queryForObject("select id from inscripcion_espera where consultorio_id = ?", UUID.class, a.consultorio());

        mvc.perform(post("/api/public/lista-espera/baja/" + tokenBajaDelEmail(a.consultorio()))).andExpect(status().isNoContent());

        assertThat(inscripciones("CANCELADA")).isEqualTo(1);
        assertThat(auditorias("INSCRIPCION_ESPERA_CANCELADA", id)).isEqualTo(1);
    }

    @Test
    void bajaConElTokenDeUnaOferta() throws Exception {
        UUID inscripcion = inscripcion(a.consultorio(), a.paciente(), "2026-12-02", "2026-12-20");
        UUID oferta = oferta(a, turno(a, a.paciente(), z("2026-12-03", "13:00"), "CANCELADO", false), z("2026-12-03", "13:00"), "ABIERTA",
                z("2026-12-03", "12:00"));
        envioConToken(a.consultorio(), oferta, inscripcion, "token-de-oferta-ficticio");

        mvc.perform(post("/api/public/lista-espera/baja/token-de-oferta-ficticio")).andExpect(status().isNoContent());

        assertThat(inscripciones("CANCELADA")).isEqualTo(1);
    }

    @Test
    void bajaRepetidaNoAuditaDeNuevo() throws Exception {
        inscribir("30111222").andExpect(status().isCreated());
        String token = tokenBajaDelEmail(a.consultorio());
        UUID id = jdbc.queryForObject("select id from inscripcion_espera where consultorio_id = ?", UUID.class, a.consultorio());

        mvc.perform(post("/api/public/lista-espera/baja/" + token)).andExpect(status().isNoContent());
        mvc.perform(post("/api/public/lista-espera/baja/" + token)).andExpect(status().isNoContent());

        assertThat(auditorias("INSCRIPCION_ESPERA_CANCELADA", id)).isEqualTo(1);
    }

    @Test
    void bajaDeUnaAsignadaOVencidaNoCambiaNada() throws Exception {
        for (String estado : List.of("ASIGNADA", "VENCIDA")) {
            UUID paciente = paciente(a.consultorio(), dniNuevo());
            UUID id = inscripcion(a.consultorio(), paciente, null, "2026-12-02", "2026-12-20", estado, AHORA);
            String token = "token-" + estado;
            jdbc.update("update inscripcion_espera set token_baja_hash = ? where id = ?", ar.turnos.auth.TokenCuentaService.hash(token), id);

            mvc.perform(post("/api/public/lista-espera/baja/" + token)).andExpect(status().isNoContent());

            assertThat(jdbc.queryForObject("select estado from inscripcion_espera where id = ?", String.class, id)).isEqualTo(estado);
        }
    }

    @Test
    void tokenDesconocidoEs404() throws Exception {
        mvc.perform(post("/api/public/lista-espera/baja/no-existe")).andExpect(status().isNotFound());
    }
}
