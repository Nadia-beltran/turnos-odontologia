package ar.turnos.turnos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import ar.turnos.pacientes.PacienteNoEncontradoException;
import ar.turnos.shared.tenancy.BaseTenantEntity;
import ar.turnos.shared.tenancy.TenantContext;
import ar.turnos.shared.tenancy.TenantContextAusenteException;
import ar.turnos.shared.tenancy.TenantViolationException;

/** Spec "Turnos aislados por consultorio" (casos del handoff de C-04). */
class TurnoAislamientoIntegrationTest extends AbstractTurnosTest {

    private List<Turno> listar() {
        return em.createQuery("select t from Turno t", Turno.class).getResultList();
    }

    @Test
    void listadoPropio() {
        Turno ta = crear(a, "10:00", false);
        Turno tb = crear(b, "10:00", false);
        List<Turno> vistos = comoConsultorio(a.consultorio(), this::listar);
        assertThat(vistos).extracting(Turno::getId).contains(ta.getId()).doesNotContain(tb.getId());
    }

    @Test
    void turnoAjenoPorIdNoSeEncuentra() {
        Turno tb = crear(b, "10:00", false);
        assertThat(comoConsultorio(a.consultorio(), () -> em.find(Turno.class, tb.getId()))).isNull();
        assertThat(comoConsultorio(b.consultorio(), () -> em.find(Turno.class, tb.getId()))).isNotNull();
    }

    @Test
    void cancelacionAjenaFallaComoTurnoInexistenteYNoCambiaNada() {
        Turno tb = crear(b, "10:00", false);
        assertThatThrownBy(() -> TenantContext.ejecutarCon(a.consultorio(), () -> turnos.cancelar(tb.getId(), CanceladoPor.CONSULTORIO)))
                .isInstanceOf(TurnoNoEncontradoException.class);
        assertThat(estado(tb.getId())).isEqualTo("RESERVADO");
    }

    @Test
    void altaEnElContextoDeASeGuardaEnA() {
        Turno t = crear(a, "10:00", false);
        assertThat(jdbc.queryForObject("select consultorio_id from turno where id = ?", UUID.class, t.getId())).isEqualTo(a.consultorio());
    }

    @Test
    void altaConPacienteDeOtroConsultorioFalla() {
        assertThatThrownBy(() -> crear(a, b.paciente(), a.consulta(), z("10:00"), false)).isInstanceOf(PacienteNoEncontradoException.class);
    }

    @Test
    void altaConConsultorioAjenoFalla() throws Exception {
        Turno t = new Turno(a.sillon(), a.paciente(), a.consulta(), z("10:00"), z("10:30"), OrigenTurno.CONSULTORIO, false, null);
        var campo = BaseTenantEntity.class.getDeclaredField("consultorioId");
        campo.setAccessible(true);
        campo.set(t, b.consultorio());
        assertThatThrownBy(() -> comoConsultorio(a.consultorio(), () -> {
            em.persist(t);
            em.flush();
            return null;
        })).isInstanceOf(TenantViolationException.class);
    }

    @Test
    void modificacionAjenaFalla() {
        Turno tb = crear(b, "10:00", false);
        assertThatThrownBy(() -> comoConsultorio(b.consultorio(), () -> {
            Turno t = em.find(Turno.class, tb.getId());
            TenantContext.ejecutarCon(a.consultorio(), () -> {
                t.confirmar();
                em.flush();
            });
            return null;
        })).isInstanceOf(TenantViolationException.class);
        assertThat(estado(tb.getId())).isEqualTo("RESERVADO");
    }

    @Test
    void consultaSinContextoFalla() {
        assertThatThrownBy(() -> tx.execute(status -> listar())).isInstanceOf(TenantContextAusenteException.class);
    }
}
