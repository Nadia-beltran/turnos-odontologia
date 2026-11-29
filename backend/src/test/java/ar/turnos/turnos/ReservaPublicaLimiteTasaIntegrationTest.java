package ar.turnos.turnos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Spec online-booking, "Límite de tasa en rutas públicas": cupos de 2 reservas y 3 consultas por IP (valores de prueba). */
@TestPropertySource(properties = {
        "app.public.limite-tasa.reservas.capacidad=2",
        "app.public.limite-tasa.consultas.capacidad=3" })
class ReservaPublicaLimiteTasaIntegrationTest extends AbstractAgendaApiTest {

    private static RequestPostProcessor desde(String ip) {
        return request -> {
            request.setRemoteAddr(ip);
            return request;
        };
    }

    private UUID consultaId;
    private String slug;
    private UUID consultorio;

    private void clinica() throws Exception {
        Clinica c = nuevoConsultorio();
        jdbc.update("update consultorio set estado = 'ACTIVO', plan = 'PAGO' where id = ?", c.id());
        jdbc.update("delete from horario_atencion where consultorio_id = ?", c.id());
        jdbc.update("insert into horario_atencion (id, consultorio_id, dia_semana, hora_inicio, hora_fin) values (?, ?, 3, '09:00', '12:00')",
                UUID.randomUUID(), c.id());
        slug = jdbc.queryForObject("select slug from consultorio where id = ?", String.class, c.id());
        consultaId = consulta(c.id());
        consultorio = c.id();
    }

    private ResultActions reservar(String ip, String hora, String dni) throws Exception {
        return mvc.perform(post("/api/public/c/" + slug + "/reservas").with(desde(ip)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"prestacionId\":\"" + consultaId + "\",\"inicio\":\"2026-12-02T" + hora + ":00-03:00\",\"nombre\":\"Paciente\","
                        + "\"apellido\":\"Ficticio\",\"dni\":\"" + dni + "\",\"email\":\"p" + dni + "@example.com\","
                        + "\"telefono\":\"+54 11 4444-0000\"}"));
    }

    private ResultActions consultar(String ip) throws Exception {
        return mvc.perform(get("/api/public/c/" + slug).with(desde(ip)));
    }

    @Test
    void laReservaSiguienteAlCupoEs429SinCrearTurnoYOtraIpNoSeAfecta() throws Exception {
        clinica();
        reservar("10.1.0.1", "09:00", "30111001").andExpect(status().isCreated());
        reservar("10.1.0.1", "09:30", "30111002").andExpect(status().isCreated());
        reservar("10.1.0.1", "10:00", "30111003").andExpect(status().isTooManyRequests());
        assertThat(contar("select count(*) from turno where consultorio_id = ?", consultorio)).isEqualTo(2);

        reservar("10.1.0.2", "10:00", "30111003").andExpect(status().isCreated());
        consultar("10.1.0.1").andExpect(status().isOk());
    }

    @Test
    void laConsultaSiguienteAlCupoEs429YLasConsultasNoConsumenElCupoDeReservas() throws Exception {
        clinica();
        for (int i = 0; i < 3; i++) {
            consultar("10.2.0.1").andExpect(status().isOk());
        }
        consultar("10.2.0.1").andExpect(status().isTooManyRequests());
        consultar("10.2.0.2").andExpect(status().isOk());

        reservar("10.2.0.1", "09:00", "30112001").andExpect(status().isCreated());
    }
}
