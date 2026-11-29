package ar.turnos.turnos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import ar.turnos.shared.tenancy.TenantContext;
import ar.turnos.turnos.TurnoService.Reprogramacion;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** C-12, spec appointment-lifecycle: token al crear y emails del turno encolados en la misma transacción. */
class TurnoEmailsIntegrationTest extends AbstractTurnosTest {

    @Autowired
    JsonMapper json;

    private <T> T enA(Supplier<T> bloque) {
        return TenantContext.ejecutarCon(a.consultorio(), bloque);
    }

    private List<Map<String, Object>> notificaciones(String tipo) {
        return jdbc.queryForList("select destinatario, payload::text as payload from notificacion where consultorio_id = ? and tipo = ?",
                a.consultorio(), tipo);
    }

    private JsonNode payload(Map<String, Object> fila) {
        return json.readTree((String) fila.get("payload"));
    }

    private String token(JsonNode payload) {
        String link = payload.get("link").asString();
        assertThat(link).contains("/t/");
        return link.substring(link.indexOf("/t/") + 3);
    }

    @Test
    void altaEmiteTokenYEncolaConfirmacionEnHoraLocal() {
        reloj.fijar(z("08:00"));
        Turno t = crear(a, "13:00", false); // 10:00 en Buenos Aires

        List<Map<String, Object>> filas = notificaciones("RESERVA_CONFIRMADA");
        assertThat(filas).singleElement().satisfies(f -> {
            assertThat(f.get("destinatario")).isEqualTo("paciente.11111111@example.com");
            JsonNode p = payload(f);
            assertThat(p.get("hora").asString()).isEqualTo("10:00");
            assertThat(p.get("fecha").asString()).isEqualTo("martes 1 de diciembre");
            assertThat(p.get("prestacion").asString()).isEqualTo("Consulta");
            assertThat(p.toString()).doesNotContain("11111111\"").doesNotContain("dni");
            assertThat(tokens.resolver(token(p)).turnoId()).isEqualTo(t.getId());
        });
        assertThat(jdbc.queryForObject("select count(*) from token_gestion where turno_id = ?", Integer.class, t.getId()))
                .isEqualTo(1);
    }

    @Test
    void cancelacionEncolaAvisoConLinkDeReserva() {
        reloj.fijar(z("08:00"));
        Turno t = crear(a, "13:00", false);

        enA(() -> turnos.cancelar(t.getId(), CanceladoPor.CONSULTORIO));

        assertThat(notificaciones("TURNO_CANCELADO")).singleElement().satisfies(f -> {
            JsonNode p = payload(f);
            assertThat(p.get("link").asString()).contains("/c/consultorio-prueba-a-");
            assertThat(p.get("hora").asString()).isEqualTo("10:00");
        });
    }

    @Test
    void reprogramacionEncolaElLinkNuevo() {
        reloj.fijar(z("08:00"));
        Turno t = crear(a, "13:00", false);

        Reprogramacion r = enA(() -> turnos.reprogramar(t.getId(), z("18:00")));

        assertThat(notificaciones("TURNO_REPROGRAMADO")).singleElement().satisfies(f -> {
            JsonNode p = payload(f);
            assertThat(p.get("hora").asString()).isEqualTo("15:00");
            assertThat(token(p)).isEqualTo(r.token());
            assertThat(tokens.resolver(token(p)).turnoId()).isEqualTo(r.turno().getId());
        });
    }

    @Test
    void altaRechazadaNoDejaEmail() {
        reloj.fijar(z("08:00"));
        crear(a, "13:00", false);
        UUID otro = paciente(a.consultorio(), "22222222");

        assertThatThrownBy(() -> crear(a, otro, a.consulta(), z("13:00"), false)).isInstanceOf(HorarioOcupadoException.class);

        assertThat(notificaciones("RESERVA_CONFIRMADA")).hasSize(1);
    }

    @Test
    void asistenciaYConfirmacionNoEncolanEmails() {
        reloj.fijar(z("08:00"));
        Turno t = crear(a, "13:00", false);
        enA(() -> turnos.confirmar(t.getId()));
        reloj.fijar(z("13:10"));

        enA(() -> turnos.registrarAsistencia(t.getId(), TurnoEstado.ATENDIDO));

        assertThat(jdbc.queryForObject("select count(*) from notificacion where consultorio_id = ?", Integer.class, a.consultorio()))
                .isEqualTo(1);
    }
}
