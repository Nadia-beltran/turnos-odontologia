package ar.turnos.turnos;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import ar.turnos.agenda.DisponibilidadService;
import ar.turnos.consultorio.ConsultorioRepository;
import ar.turnos.consultorio.PrestacionRepository;
import ar.turnos.shared.tenancy.TenantContext;

/**
 * Spec "availability" contra PostgreSQL real: lo que depende de la base (turnos cancelados, bloqueos, aislamiento).
 * Martes 2026-12-01, franja 09:00-12:00 local (UTC-3) = 12:00Z a 15:00Z; reloj fijo el día anterior.
 */
class DisponibilidadIntegrationTest extends AbstractTurnosTest {

    private static final LocalDate MARTES = LocalDate.of(2026, 12, 1);

    @Autowired
    private DisponibilidadService disponibilidad;

    @Autowired
    private ConsultorioRepository consultorios;

    @Autowired
    private PrestacionRepository prestaciones;

    @BeforeEach
    void franjaYReloj() {
        reloj.fijar(Instant.parse("2026-11-30T00:00:00Z"));
        franja(a.consultorio());
    }

    private void franja(UUID consultorio) {
        jdbc.update("insert into horario_atencion (id, consultorio_id, dia_semana, hora_inicio, hora_fin) values (?, ?, 2, '09:00', '12:00')",
                UUID.randomUUID(), consultorio);
    }

    private List<Instant> calcular(Clinica c) {
        return TenantContext.ejecutarCon(c.consultorio(), () -> disponibilidad.calcular(
                consultorios.findById(c.consultorio()).orElseThrow(), prestaciones.findById(c.consulta()).orElseThrow(), MARTES,
                MARTES));
    }

    @Test
    void sinTurnosOfreceTodaLaFranja() {
        assertThat(calcular(a)).hasSize(11).first().isEqualTo(z("12:00"));
    }

    @Test
    void turnoActivoOcupaYCancelarLoLibera() {
        Turno t = crear(a, "12:00", false);
        assertThat(calcular(a)).doesNotContain(z("12:00"), z("12:15")).contains(z("12:30"));

        TenantContext.ejecutarCon(a.consultorio(), () -> turnos.cancelar(t.getId(), CanceladoPor.CONSULTORIO));
        assertThat(calcular(a)).contains(z("12:00"), z("12:15"));
    }

    @Test
    void sobreturnoTambienOcupa() {
        crear(a, "12:00", false);
        crear(a, "12:00", true);
        assertThat(calcular(a)).doesNotContain(z("12:00"));
    }

    @Test
    void bloqueoRealQuitaSuHorario() {
        jdbc.update("insert into bloqueo (id, consultorio_id, inicio, fin, tipo) values (?, ?, ?::timestamptz, ?::timestamptz, 'OTRO')",
                UUID.randomUUID(), a.consultorio(), "2026-12-01T13:00:00Z", "2026-12-01T14:00:00Z");
        assertThat(calcular(a)).contains(z("12:30"), z("14:00")).doesNotContain(z("12:45"), z("13:00"), z("13:45"));
    }

    @Test
    void turnosYFranjasDeOtroConsultorioNoAfectan() {
        crear(b, "12:00", false);
        assertThat(calcular(a)).contains(z("12:00"));
        assertThat(calcular(b)).isEmpty(); // B no cargó franjas
    }
}
