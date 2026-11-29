package ar.turnos.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import ar.turnos.notificaciones.EnviadorEmail;
import ar.turnos.notificaciones.ProcesadorNotificaciones;

/** Spec saas-administration "Efecto de la suspensión" (RN-MT-03): sin reservas ni emails mientras dura, y todo vuelve al reactivar. */
@TestPropertySource(properties = {
        "app.public.limite-tasa.reservas.capacidad=100000",
        "app.public.limite-tasa.consultas.capacidad=100000" })
class SuspensionEfectoIntegrationTest extends AbstractAdminTest {

    @Autowired
    ProcesadorNotificaciones procesador;

    @MockitoBean
    EnviadorEmail enviador;

    private UUID activo(Clinica c) {
        jdbc.update("update consultorio set estado = 'ACTIVO' where id = ?", c.id());
        return c.id();
    }

    @Test
    void unConsultorioSuspendidoRechazaLaReservaOnline() throws Exception {
        Clinica c = nuevoConsultorio();
        UUID id = activo(c);
        String slug = jdbc.queryForObject("select slug from consultorio where id = ?", String.class, id);
        UUID consulta = jdbc.queryForObject("select id from prestacion where consultorio_id = ? and nombre = 'Consulta'", UUID.class, id);
        reloj.fijar(Instant.parse("2026-12-01T12:00:00Z"));

        cambiar(id, "{\"estado\":\"SUSPENDIDO\"}").andExpect(status().isOk());

        mvc.perform(post("/api/public/c/" + slug + "/reservas").contentType(MediaType.APPLICATION_JSON)
                .content("{\"prestacionId\":\"" + consulta + "\",\"inicio\":\"2026-12-02T09:00:00-03:00\",\"nombre\":\"Paciente\","
                        + "\"apellido\":\"Ficticio\",\"dni\":\"99000301\",\"email\":\"paciente.ficticio@ejemplo.test\","
                        + "\"telefono\":\"+54 11 0000-0002\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.type").value("/problems/reservas-no-disponibles"));
        assertThat(jdbc.queryForObject("select count(*) from turno where consultorio_id = ?", Integer.class, id)).isZero();
    }

    @Test
    void alReactivarSaleElEmailPendienteQueQuedoEnEspera() throws Exception {
        UUID id = activo(nuevoConsultorio());
        UUID notificacion = UUID.randomUUID();
        // prioridad 1 y fecha lejana: es la primera de la selección del outbox aunque haya otras filas en la base
        jdbc.update("insert into notificacion (id, consultorio_id, tipo, prioridad, destinatario, payload, estado, programada_para) "
                + "values (?, ?, 'VERIFICACION_EMAIL', 1, 'destino@ejemplo.test', '{\"link\":\"https://ejemplo.test/v\"}'::jsonb, 'PENDIENTE', '2000-01-01T00:00:00Z')",
                notificacion, id);

        cambiar(id, "{\"estado\":\"SUSPENDIDO\"}").andExpect(status().isOk());
        procesador.ejecutar();
        assertThat(estadoNotificacion(notificacion)).isEqualTo("PENDIENTE");

        cambiar(id, "{\"estado\":\"ACTIVO\"}").andExpect(status().isOk());
        procesador.ejecutar();

        assertThat(estadoNotificacion(notificacion)).isEqualTo("ENVIADA");
        verify(enviador, atLeastOnce()).enviar(any());
    }

    private String estadoNotificacion(UUID id) {
        return jdbc.queryForObject("select estado from notificacion where id = ?", String.class, id);
    }
}
