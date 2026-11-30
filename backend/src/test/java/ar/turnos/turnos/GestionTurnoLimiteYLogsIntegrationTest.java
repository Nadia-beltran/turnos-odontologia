package ar.turnos.turnos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import ar.turnos.shared.tenancy.TenantContext;

/**
 * C-15 RN-SG-05 y RN-SG-01/06: las rutas por token comparten el límite de tasa de {@code /api/public/**}, no piden sesión
 * ni CSRF, y ni el token ni el DNI llegan a los logs. Cupo de prueba: 3 por IP.
 */
@ExtendWith(OutputCaptureExtension.class)
@TestPropertySource(properties = {
        "app.public.limite-tasa.reservas.capacidad=100000",
        "app.public.limite-tasa.consultas.capacidad=3" })
class GestionTurnoLimiteYLogsIntegrationTest extends AbstractAgendaApiTest {

    @Autowired
    TurnoService turnoService;
    @Autowired
    TokenService tokens;

    private static RequestPostProcessor desde(String ip) {
        return request -> {
            request.setRemoteAddr(ip);
            return request;
        };
    }

    @Test
    void laAccionSiguienteAlCupoEs429SinSesionNiCsrfYOtraIpNoSeAfecta() throws Exception {
        for (int i = 0; i < 3; i++) {
            // Sin sesión ni CSRF: un token inexistente llega al controller y responde 404, no 401 ni 403.
            mvc.perform(post("/api/public/turnos/inexistente-" + i + "/confirmar").with(desde("10.3.0.1")))
                    .andExpect(status().isNotFound());
        }
        mvc.perform(post("/api/public/turnos/inexistente-3/confirmar").with(desde("10.3.0.1")))
                .andExpect(status().isTooManyRequests());

        mvc.perform(post("/api/public/turnos/inexistente-4/confirmar").with(desde("10.3.0.2"))).andExpect(status().isNotFound());
        mvc.perform(get("/api/public/turnos/inexistente-5").with(desde("10.3.0.1"))).andExpect(status().isNotFound());
    }

    @Test
    void ningunaRespuestaDejaElTokenNiElDniEnLosLogs(CapturedOutput salida) throws Exception {
        Clinica c = nuevoConsultorio();
        String dni = "30999888";
        UUID paciente = paciente(c.id(), dni, "Ficticio");
        String token = TenantContext.ejecutarCon(c.id(), () -> {
            Turno t = turnoService.crear(paciente, consulta(c.id()), Instant.parse("2026-12-04T13:00:00Z"), OrigenTurno.CONSULTORIO, false);
            tokens.revocar(t.getId());
            return tokens.emitir(t.getId());
        });
        String inexistente = "TokenInexistenteSecreto0123456789";

        mvc.perform(get("/api/public/turnos/" + token).with(desde("10.3.1.1"))).andExpect(status().isOk());
        mvc.perform(post("/api/public/turnos/" + token + "/confirmar").with(desde("10.3.1.1"))).andExpect(status().isOk());
        mvc.perform(post("/api/public/turnos/" + token + "/cancelar").with(desde("10.3.1.1"))).andExpect(status().isOk());
        mvc.perform(get("/api/public/turnos/" + inexistente).with(desde("10.3.1.2"))).andExpect(status().isNotFound());

        assertThat(salida.getAll()).doesNotContain(token).doesNotContain(inexistente).doesNotContain(dni);
    }
}
