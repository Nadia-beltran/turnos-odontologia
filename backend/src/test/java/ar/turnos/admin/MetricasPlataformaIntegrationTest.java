package ar.turnos.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;

import tools.jackson.databind.json.JsonMapper;

/**
 * Spec saas-administration "Métricas de plataforma". La base se comparte con otros tests, así que cada caso mide la
 * diferencia contra las métricas previas. El reloj queda a 2026-11-30 23:30 UTC (último día del mes y del día).
 */
@TestPropertySource(properties = "app.mail.daily-quota=2")
class MetricasPlataformaIntegrationTest extends AbstractAdminTest {

    private static final Instant AHORA = Instant.parse("2026-11-30T23:30:00Z");

    @Autowired
    JsonMapper json;

    private MetricasResponse metricas() throws Exception {
        reloj.fijar(AHORA);
        return json.readValue(pedir("/api/admin/metricas").andExpect(status().isOk()).andReturn().getResponse().getContentAsString(),
                MetricasResponse.class);
    }

    private static MetricasResponse.Mes mes(MetricasResponse m, String yyyyMm) {
        return m.meses().stream().filter(x -> x.mes().equals(yyyyMm)).findFirst().orElseThrow();
    }

    private UUID turno(UUID consultorio, UUID paciente, String inicioUtc, String estado) {
        UUID id = UUID.randomUUID();
        Instant inicio = Instant.parse(inicioUtc);
        jdbc.update("insert into turno (id, consultorio_id, sillon_id, paciente_id, prestacion_id, inicio, fin, estado, origen) "
                + "values (?, ?, (select id from sillon where consultorio_id = ?), ?, "
                + "(select id from prestacion where consultorio_id = ? and nombre = 'Consulta'), ?, ?, ?, 'CONSULTORIO')",
                id, consultorio, consultorio, paciente, consultorio, Timestamp.from(inicio),
                Timestamp.from(inicio.plusSeconds(1800)), estado);
        return id;
    }

    private UUID paciente(UUID consultorio, String dni) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into paciente (id, consultorio_id, dni, nombre, apellido, email, telefono) values (?, ?, ?, 'Paciente', 'Ficticio', ?, '+54 11 0000-0001')",
                id, consultorio, dni, "paciente." + dni + "@ejemplo.test");
        return id;
    }

    private void email(UUID consultorio, String estado, String programadaPara, String enviadaAt) {
        jdbc.update("insert into notificacion (id, consultorio_id, tipo, prioridad, destinatario, payload, estado, programada_para, enviada_at) "
                + "values (?, ?, 'RESERVA_CONFIRMADA', 1, 'destino@ejemplo.test', '{}'::jsonb, ?, ?, ?)", UUID.randomUUID(),
                consultorio, estado, Timestamp.from(Instant.parse(programadaPara)),
                enviadaAt == null ? null : Timestamp.from(Instant.parse(enviadaAt)));
    }

    @Test
    void cuentaTurnosActivosYEmailsDeDosConsultoriosEnElMesActual() throws Exception {
        UUID a = nuevoConsultorio().id();
        UUID b = nuevoConsultorio().id();
        MetricasResponse antes = metricas();

        UUID pa = paciente(a, "99000201");
        turno(a, pa, "2026-11-10T12:00:00Z", "RESERVADO");
        turno(a, pa, "2026-11-11T12:00:00Z", "CONFIRMADO");
        turno(a, pa, "2026-11-12T12:00:00Z", "ATENDIDO");
        turno(a, pa, "2026-11-13T12:00:00Z", "CANCELADO");
        UUID pb = paciente(b, "99000202");
        turno(b, pb, "2026-11-10T12:00:00Z", "RESERVADO");
        turno(b, pb, "2026-11-30T23:59:00Z", "AUSENTE");           // último minuto de noviembre UTC: cuenta en noviembre
        turno(b, pb, "2026-12-01T00:30:00Z", "RESERVADO");          // ya es diciembre UTC: no cuenta
        turno(b, pb, "2026-05-31T23:59:00Z", "RESERVADO");          // fuera de la ventana de 6 meses
        email(a, "ENVIADA", "2026-11-30T09:00:00Z", "2026-11-30T10:00:00Z");
        email(a, "ENVIADA", "2026-11-29T09:00:00Z", "2026-11-29T23:59:00Z");   // ayer UTC: mes sí, hoy no
        email(b, "ENVIADA", "2026-11-30T09:00:00Z", "2026-11-30T11:00:00Z");
        email(b, "ENVIADA", "2026-11-30T09:00:00Z", "2026-11-30T12:00:00Z");
        email(b, "FALLIDA", "2026-11-20T09:00:00Z", null);

        MetricasResponse despues = metricas();

        assertThat(mes(despues, "2026-11").turnos() - mes(antes, "2026-11").turnos()).isEqualTo(5);
        assertThat(mes(despues, "2026-11").emailsEnviados() - mes(antes, "2026-11").emailsEnviados()).isEqualTo(4);
        assertThat(mes(despues, "2026-11").emailsFallidos() - mes(antes, "2026-11").emailsFallidos()).isEqualTo(1);
        assertThat(despues.cuotaHoy().enviados() - antes.cuotaHoy().enviados()).isEqualTo(3);
        assertThat(despues.consultorios().activos() + despues.consultorios().pendientesVerificacion()
                + despues.consultorios().suspendidos()).isGreaterThanOrEqualTo(2);
    }

    @Test
    void devuelveSeisMesesDeJunioANoviembreSinNegativos() throws Exception {
        MetricasResponse m = metricas();

        assertThat(m.meses()).extracting(MetricasResponse.Mes::mes)
                .containsExactly("2026-06", "2026-07", "2026-08", "2026-09", "2026-10", "2026-11");
        assertThat(m.meses()).allSatisfy(x -> assertThat(x.turnos()).isGreaterThanOrEqualTo(0));
        assertThat(m.cuotaHoy().cuotaDiaria()).isEqualTo(2);
    }

    @Test
    void laCuotaSuperadaNoSeRecorta() throws Exception {
        UUID a = nuevoConsultorio().id();
        for (int i = 0; i < 3; i++) {
            email(a, "ENVIADA", "2026-11-30T09:00:00Z", "2026-11-30T1" + i + ":00:00Z");
        }

        MetricasResponse m = metricas();

        assertThat(m.cuotaHoy().enviados()).isGreaterThanOrEqualTo(3);
        assertThat(m.cuotaHoy().porcentaje()).isEqualTo(m.cuotaHoy().enviados() * 100 / 2).isGreaterThanOrEqualTo(150);
    }

    @Test
    void cuentaLosPendientesVencidosPeroNoLosFuturos() throws Exception {
        UUID a = nuevoConsultorio().id();
        int antes = metricas().cuotaHoy().pendientesVencidos();

        email(a, "PENDIENTE", "2026-11-30T20:00:00Z", null);
        email(a, "PENDIENTE", "2026-12-02T20:00:00Z", null);

        assertThat(metricas().cuotaHoy().pendientesVencidos() - antes).isEqualTo(1);
    }
}
