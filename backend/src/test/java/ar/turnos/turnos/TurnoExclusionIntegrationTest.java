package ar.turnos.turnos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import ar.turnos.pacientes.PacienteNoEncontradoException;
import ar.turnos.shared.tenancy.TenantContext;

/** Spec appointment-lifecycle: alta, duración fijada y exclusión de solapamientos en la base. */
class TurnoExclusionIntegrationTest extends AbstractTurnosTest {

    private void assertOcupado(Clinica c, String hora, boolean sobreturno) {
        int antes = turnosDe(c.consultorio());
        assertThatThrownBy(() -> crear(c, hora, sobreturno)).isInstanceOf(HorarioOcupadoException.class);
        assertThat(turnosDe(c.consultorio())).isEqualTo(antes);
    }

    @Test
    void turnoManualQuedaReservadoEnElSillonDeA() {
        Turno t = crear(a, "13:00", false);
        var fila = jdbc.queryForMap("select estado, sillon_id, es_sobreturno, origen, inicio at time zone 'UTC' as inicio, fin at time zone 'UTC' as fin from turno where id = ?", t.getId());
        assertThat(fila).containsEntry("estado", "RESERVADO").containsEntry("sillon_id", a.sillon())
                .containsEntry("es_sobreturno", false).containsEntry("origen", "CONSULTORIO");
        assertThat(t.getInicio()).isEqualTo(z("13:00"));
        assertThat(t.getFin()).isEqualTo(z("13:30"));
        assertThat(auditorias("TURNO_CREADO", t.getId())).isEqualTo(1);
    }

    @Test
    void pacienteDeOtroConsultorioFallaSinCrearNada() {
        assertThatThrownBy(() -> crear(a, b.paciente(), a.consulta(), z("13:00"), false))
                .isInstanceOf(PacienteNoEncontradoException.class);
        assertThat(turnosDe(a.consultorio())).isZero();
    }

    @Test
    void prestacionDeOtroConsultorioFallaSinCrearNada() {
        assertThatThrownBy(() -> crear(a, a.paciente(), b.consulta(), z("13:00"), false))
                .isInstanceOf(PrestacionNoEncontradaException.class);
        assertThat(turnosDe(a.consultorio())).isZero();
    }

    @Test
    void turnoSuperpuestoFallaComoHorarioOcupado() {
        crear(a, "10:00", false);
        assertOcupado(a, "10:15", false);
    }

    @Test
    void turnosContiguosSeAceptan() {
        crear(a, "10:00", false);
        crear(a, "10:30", false);
        assertThat(turnosDe(a.consultorio())).isEqualTo(2);
    }

    @Test
    void horarioLiberadoPorCancelacionSePuedeReservar() {
        Turno t = crear(a, "10:00", false);
        TenantContext.ejecutarCon(a.consultorio(), () -> turnos.cancelar(t.getId(), CanceladoPor.CONSULTORIO));
        crear(a, "10:00", false);
        assertThat(turnosDe(a.consultorio())).isEqualTo(2);
    }

    @Test
    void turnoAusenteSigueOcupando() {
        Turno t = crear(a, "10:00", false);
        jdbc.update("update turno set estado = 'AUSENTE' where id = ?", t.getId());
        assertOcupado(a, "10:00", false);
    }

    @Test
    void sobreturnoSobreUnTurnoActivo() {
        Turno t = crear(a, "10:00", false);
        jdbc.update("update turno set estado = 'CONFIRMADO' where id = ?", t.getId());
        Turno sobre = crear(a, "10:00", true);
        assertThat(jdbc.queryForObject("select es_sobreturno from turno where id = ?", Boolean.class, sobre.getId())).isTrue();
    }

    @Test
    void turnoComunSobreUnSobreturno() {
        crear(a, "10:00", true);
        crear(a, "10:00", false);
        assertThat(turnosDe(a.consultorio())).isEqualTo(2);
    }

    @Test
    void mismoHorarioEnDosConsultorios() {
        crear(a, "10:00", false);
        crear(b, "10:00", false);
        assertThat(turnosDe(b.consultorio())).isEqualTo(1);
    }

    @Test
    void prestacionModificadaDespuesNoCambiaElTurno() {
        UUID limpieza = prestacion(a.consultorio(), "Limpieza", 45);
        Turno t = crear(a, a.paciente(), limpieza, z("10:00"), false);
        jdbc.update("update prestacion set duracion_min = 60 where id = ?", limpieza);
        Instant fin = jdbc.queryForObject("select fin from turno where id = ?", java.sql.Timestamp.class, t.getId()).toInstant();
        assertThat(fin).isEqualTo(z("10:45"));
    }

    @Test
    void altaRechazadaNoDejaAuditoria() {
        crear(a, "10:00", false);
        int antes = jdbc.queryForObject("select count(*) from auditoria where accion = 'TURNO_CREADO' and consultorio_id = ?",
                Integer.class, a.consultorio());
        assertOcupado(a, "10:00", false);
        assertThat(jdbc.queryForObject("select count(*) from auditoria where accion = 'TURNO_CREADO' and consultorio_id = ?",
                Integer.class, a.consultorio())).isEqualTo(antes);
    }

    @Test
    void turnosActivosEntreExcluyeCanceladosYContiguos() {
        Turno t1 = crear(a, "10:00", false);
        Turno t2 = crear(a, "11:00", false);
        TenantContext.ejecutarCon(a.consultorio(), () -> turnos.cancelar(t2.getId(), CanceladoPor.SISTEMA));
        var vistos = TenantContext.ejecutarCon(a.consultorio(), () -> turnos.turnosActivosEntre(z("09:00"), z("10:00")));
        assertThat(vistos).isEmpty();
        var activos = TenantContext.ejecutarCon(a.consultorio(), () -> turnos.turnosActivosEntre(z("09:00"), z("12:00")));
        assertThat(activos).extracting(Turno::getId).containsExactly(t1.getId());
    }
}
