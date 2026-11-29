package ar.turnos.turnos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;

/** Spec online-booking, "Carrera por el mismo horario": dos pacientes a la vez, una reserva y un 409 con alternativas. */
@TestPropertySource(properties = {
        "app.public.limite-tasa.reservas.capacidad=100000",
        "app.public.limite-tasa.consultas.capacidad=100000" })
class ReservaPublicaConcurrenciaIntegrationTest extends AbstractAgendaApiTest {

    private int reservar(String slug, UUID prestacion, String hora, String dni) throws Exception {
        return mvc.perform(post("/api/public/c/" + slug + "/reservas").contentType(MediaType.APPLICATION_JSON)
                .content("{\"prestacionId\":\"" + prestacion + "\",\"inicio\":\"2026-12-02T" + hora + ":00-03:00\",\"nombre\":\"Paciente\","
                        + "\"apellido\":\"Ficticio\",\"dni\":\"" + dni + "\",\"email\":\"p" + dni + "@example.com\","
                        + "\"telefono\":\"+54 11 4444-0000\"}")).andReturn().getResponse().getStatus();
    }

    @Test
    void dosPacientesPorElMismoHorarioReservaUnoSolo() throws Exception {
        Clinica c = nuevoConsultorio();
        jdbc.update("update consultorio set estado = 'ACTIVO', plan = 'PAGO' where id = ?", c.id());
        jdbc.update("delete from horario_atencion where consultorio_id = ?", c.id());
        jdbc.update("insert into horario_atencion (id, consultorio_id, dia_semana, hora_inicio, hora_fin) values (?, ?, 3, '09:00', '18:00')",
                UUID.randomUUID(), c.id());
        String slug = jdbc.queryForObject("select slug from consultorio where id = ?", String.class, c.id());
        UUID prestacion = consulta(c.id());

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int i = 0; i < 5; i++) {
                String hora = String.format("%02d:00", 9 + i);
                CountDownLatch largada = new CountDownLatch(1);
                List<Future<Integer>> resultados = List.of("3011" + i + "001", "3011" + i + "002").stream()
                        .map(dni -> pool.submit(() -> {
                            largada.await();
                            return reservar(slug, prestacion, hora, dni);
                        })).toList();
                largada.countDown();

                List<Integer> estados = List.of(resultados.get(0).get(), resultados.get(1).get());
                assertThat(estados).as("iteración %d", i).containsExactlyInAnyOrder(201, 409);
                assertThat(contar("select count(*) from turno where consultorio_id = ? and estado = 'RESERVADO' and inicio = ?::timestamptz",
                        c.id(), "2026-12-02T" + (12 + i) + ":00:00Z")).isEqualTo(1);
            }
            assertThat(contar("select count(*) from notificacion where tipo = 'RESERVA_CONFIRMADA' and destinatario like 'p3011%'"))
                    .isEqualTo(5);
        } finally {
            pool.shutdownNow();
        }
    }
}
