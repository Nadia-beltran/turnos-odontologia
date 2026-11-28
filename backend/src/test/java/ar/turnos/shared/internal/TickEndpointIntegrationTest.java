package ar.turnos.shared.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import ar.turnos.notificaciones.NotificacionService;
import ar.turnos.notificaciones.TipoNotificacion;
import ar.turnos.shared.MailpitClient;
import ar.turnos.shared.tenancy.AbstractTenantIsolationTest;

/** El tick externo corre el outbox de punta a punta (C-05 tarea 6.2, cableada al fusionar C-03). */
@AutoConfigureMockMvc
@TestPropertySource(properties = "app.internal-tick-secret=" + TickEndpointIntegrationTest.SECRETO)
class TickEndpointIntegrationTest extends AbstractTenantIsolationTest {

    static final String SECRETO = "secreto-ficticio-de-integracion-0123456789";

    @Autowired
    MockMvc mvc;
    @Autowired
    NotificacionService service;
    @Autowired
    MailpitClient mailpit;

    private String dest;

    @BeforeEach
    void outboxConUnaNotificacionVencida() {
        jdbc.update("delete from notificacion");
        mailpit.vaciar();
        dest = "paciente-" + UUID.randomUUID() + "@example.test";
        comoConsultorio(consultorioA(), () -> service.encolar(TipoNotificacion.RESERVA_CONFIRMADA, dest,
                Map.of("nombre", "Ana"), Instant.now().minus(1, ChronoUnit.MINUTES)));
    }

    private String estado() {
        return jdbc.queryForObject("select estado from notificacion where destinatario = ?", String.class, dest);
    }

    @Test
    void tickValidoEnviaLaNotificacion() throws Exception {
        mvc.perform(post("/api/internal/tick").header("X-Tick-Secret", SECRETO))
                .andExpect(status().isNoContent());

        assertThat(estado()).isEqualTo("ENVIADA");
        assertThat(mailpit.mensajes()).hasSize(1);
    }

    @Test
    void tickRechazadoNoProcesaNada() throws Exception {
        mvc.perform(post("/api/internal/tick").header("X-Tick-Secret", "incorrecto"))
                .andExpect(status().isUnauthorized());

        assertThat(estado()).isEqualTo("PENDIENTE");
        assertThat(mailpit.mensajes()).isEmpty();
    }
}
