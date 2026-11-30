package ar.turnos.turnos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Timestamp;
import java.time.Instant;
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

/**
 * C-15, spec appointment-reminders: el recordatorio se encola al crear o reprogramar y se descarta al cancelar o
 * reprogramar, en la misma transacción. {@code horas_recordatorio} es 48 por defecto y el turno es el 2026-12-01 13:00Z.
 */
class TurnoServiceIntegrationTest extends AbstractTurnosTest {

    private static final Instant HACE_6_DIAS = Instant.parse("2026-11-25T08:00:00Z");

    @Autowired
    JsonMapper json;

    private <T> T enA(Supplier<T> bloque) {
        return TenantContext.ejecutarCon(a.consultorio(), bloque);
    }

    private List<Map<String, Object>> recordatorios(UUID turno) {
        return jdbc.queryForList(
                "select estado, programada_para, turno_id, payload::text as payload from notificacion where tipo = 'RECORDATORIO' and turno_id = ?",
                turno);
    }

    private JsonNode payload(Map<String, Object> fila) {
        return json.readTree((String) fila.get("payload"));
    }

    // --- Alta y reprogramación: se encola (D6)

    @Test
    void altaConMasDeLasHorasConfiguradasProgramaElRecordatorio() {
        reloj.fijar(HACE_6_DIAS);
        Turno t = crear(a, "13:00", false);

        assertThat(recordatorios(t.getId())).singleElement().satisfies(f -> {
            assertThat(f.get("estado")).isEqualTo("PENDIENTE");
            assertThat(((Timestamp) f.get("programada_para")).toInstant()).isEqualTo(z("13:00").minusSeconds(48 * 3600));
            JsonNode p = payload(f);
            String link = p.get("link").asString();
            assertThat(tokens.resolver(link.substring(link.indexOf("/t/") + 3)).turnoId()).isEqualTo(t.getId());
            // 13:00Z = 10:00 en Buenos Aires; el límite es 24 h antes.
            assertThat(p.get("limiteFecha").asString()).isEqualTo("lunes 30 de noviembre");
            assertThat(p.get("limiteHora").asString()).isEqualTo("10:00");
        });
    }

    @Test
    void elPayloadDelRecordatorioNoLlevaDni() {
        reloj.fijar(HACE_6_DIAS);
        Turno t = crear(a, "13:00", false);

        String payload = (String) recordatorios(t.getId()).get(0).get("payload");

        assertThat(payload).doesNotContain("11111111").doesNotContain("dni");
    }

    @Test
    void altaConMenosAntelacionQueLasHorasConfiguradasNoProgramaNada() {
        reloj.fijar(Instant.parse("2026-11-30T07:00:00Z")); // 30 h antes del turno, con 48 configuradas
        Turno t = crear(a, "13:00", false);

        assertThat(recordatorios(t.getId())).isEmpty();
    }

    @Test
    void reprogramacionProgramaElRecordatorioDelTurnoNuevoConSuLink() {
        reloj.fijar(HACE_6_DIAS);
        Turno original = crear(a, "13:00", false);

        Reprogramacion r = enA(() -> turnos.reprogramar(original.getId(), z("18:00")));

        assertThat(recordatorios(r.turno().getId())).singleElement().satisfies(f -> {
            String link = payload(f).get("link").asString();
            assertThat(link).endsWith("/t/" + r.token());
        });
    }

    @Test
    void altaRechazadaPorHorarioOcupadoNoDejaNingunaNotificacion() {
        reloj.fijar(HACE_6_DIAS);
        crear(a, "13:00", false);
        UUID otro = paciente(a.consultorio(), "22222222");
        int antes = jdbc.queryForObject("select count(*) from notificacion where consultorio_id = ?", Integer.class, a.consultorio());

        assertThatThrownBy(() -> crear(a, otro, a.consulta(), z("13:00"), false)).isInstanceOf(HorarioOcupadoException.class);

        assertThat(jdbc.queryForObject("select count(*) from notificacion where consultorio_id = ?", Integer.class, a.consultorio()))
                .isEqualTo(antes);
    }

    // --- Cancelación y reprogramación: se descarta (D8)

    @Test
    void cancelacionDesdeElPanelDescartaElRecordatorio() {
        reloj.fijar(HACE_6_DIAS);
        Turno t = crear(a, "13:00", false);

        enA(() -> turnos.cancelar(t.getId(), CanceladoPor.CONSULTORIO));

        assertThat(recordatorios(t.getId())).singleElement().satisfies(f -> assertThat(f.get("estado")).isEqualTo("DESCARTADA"));
    }

    @Test
    void cancelacionPorElSistemaTambienLoDescarta() {
        // Los bloqueos solo listan los turnos afectados y cada uno termina en cancelar: cubre a todos los actores.
        reloj.fijar(HACE_6_DIAS);
        Turno t = crear(a, "13:00", false);

        enA(() -> turnos.cancelar(t.getId(), CanceladoPor.SISTEMA));

        assertThat(recordatorios(t.getId())).singleElement().satisfies(f -> assertThat(f.get("estado")).isEqualTo("DESCARTADA"));
    }

    @Test
    void reprogramacionExitosaDescartaElDelOriginal() {
        reloj.fijar(HACE_6_DIAS);
        Turno original = crear(a, "13:00", false);

        enA(() -> turnos.reprogramar(original.getId(), z("18:00")));

        assertThat(recordatorios(original.getId())).singleElement()
                .satisfies(f -> assertThat(f.get("estado")).isEqualTo("DESCARTADA"));
    }

    @Test
    void reprogramacionFallidaDejaPendienteElRecordatorioOriginal() {
        reloj.fijar(HACE_6_DIAS);
        Turno original = crear(a, "13:00", false);
        crear(a, paciente(a.consultorio(), "22222222"), a.consulta(), z("18:00"), false);

        assertThatThrownBy(() -> enA(() -> turnos.reprogramar(original.getId(), z("18:00"))))
                .isInstanceOf(HorarioOcupadoException.class);

        assertThat(recordatorios(original.getId())).singleElement()
                .satisfies(f -> assertThat(f.get("estado")).isEqualTo("PENDIENTE"));
    }
}
