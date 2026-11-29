package ar.turnos.turnos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;

/** RN-SG-01 y RN-SG-06: una reserva pública (con éxito y rechazada) no deja DNI, email ni teléfono en los logs. */
@ExtendWith(OutputCaptureExtension.class)
@TestPropertySource(properties = {
        "app.public.limite-tasa.reservas.capacidad=100000",
        "app.public.limite-tasa.consultas.capacidad=100000" })
class ReservaPublicaSinDatosEnLogsIntegrationTest extends AbstractAgendaApiTest {

    @Test
    void reservaYRechazoNoFiltranDatosDelPaciente(CapturedOutput salida) throws Exception {
        Clinica c = nuevoConsultorio();
        jdbc.update("update consultorio set estado = 'ACTIVO', plan = 'PAGO' where id = ?", c.id());
        jdbc.update("delete from horario_atencion where consultorio_id = ?", c.id());
        jdbc.update("insert into horario_atencion (id, consultorio_id, dia_semana, hora_inicio, hora_fin) values (?, ?, 3, '09:00', '10:00')",
                UUID.randomUUID(), c.id());
        String slug = jdbc.queryForObject("select slug from consultorio where id = ?", String.class, c.id());
        String dni = "30777888";
        String email = "sin.fuga.publica@example.com";
        String telefono = "+54 11 7777-8888";
        String cuerpo = "{\"prestacionId\":\"" + consulta(c.id()) + "\",\"inicio\":\"2026-12-02T09:00:00-03:00\",\"nombre\":\"Paciente\","
                + "\"apellido\":\"Ficticio\",\"dni\":\"" + dni + "\",\"email\":\"" + email + "\",\"telefono\":\"" + telefono + "\"}";

        mvc.perform(post("/api/public/c/" + slug + "/reservas").contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/public/c/" + slug + "/reservas").contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isConflict());

        assertThat(salida.getAll()).doesNotContain(dni, email, telefono);
    }
}
