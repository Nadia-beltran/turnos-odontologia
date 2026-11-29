package ar.turnos.listaespera;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;

/** Spec waitlist, "Aceptaciones concurrentes": dos destinatarios aceptan a la vez; repetido varias veces como en C-10. */
class OfertaConcurrenciaIntegrationTest extends AbstractListaEsperaTest {

    private int aceptar(String token) throws Exception {
        return mvc.perform(post("/api/public/ofertas/" + token + "/aceptar")).andReturn().getResponse().getStatus();
    }

    @Test
    void dosAceptacionesSimultaneasDejanUnTurnoYUnaOfertaTomada() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int i = 0; i < 5; i++) {
                Instant inicio = Instant.parse("2026-12-0" + (3 + i) + "T13:00:00Z");
                UUID liberado = turno(a, a.paciente(), inicio, "CANCELADO", false);
                UUID oferta = oferta(a, liberado, inicio, "ABIERTA", inicio.minusSeconds(3600));
                for (String t : List.of("a", "b")) {
                    UUID insc = inscripcion(a.consultorio(), paciente(a.consultorio(), dniNuevo()), "2026-12-01", "2026-12-10");
                    envioConToken(a.consultorio(), oferta, insc, "token-" + t + i);
                }
                int vuelta = i;
                CountDownLatch largada = new CountDownLatch(1);
                List<Future<Integer>> resultados = List.of("a", "b").stream().map(t -> pool.submit(() -> {
                    largada.await();
                    return aceptar("token-" + t + vuelta);
                })).toList();
                largada.countDown();

                assertThat(List.of(resultados.get(0).get(), resultados.get(1).get())).containsExactlyInAnyOrder(200, 409);
                assertThat(contar("select count(*) from turno where consultorio_id = ? and inicio = ? and estado not in ('CANCELADO','REPROGRAMADO')",
                        a.consultorio(), java.sql.Timestamp.from(inicio))).isEqualTo(1);
                assertThat(jdbc.queryForObject("select estado from oferta_hueco where id = ?", String.class, oferta)).isEqualTo("TOMADA");
                assertThat(contar("select count(*) from inscripcion_espera where consultorio_id = ? and estado = 'ASIGNADA'", a.consultorio()))
                        .isEqualTo(i + 1);
            }
        } finally {
            pool.shutdownNow();
        }
    }
}
