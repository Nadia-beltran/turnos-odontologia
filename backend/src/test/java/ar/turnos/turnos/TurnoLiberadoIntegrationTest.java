package ar.turnos.turnos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import ar.turnos.shared.tenancy.TenantContext;

/** Spec "Aviso de turno liberado": solo después del commit y solo al cancelar o reprogramar. */
class TurnoLiberadoIntegrationTest extends AbstractTurnosTest {

    @Test
    void cancelacionConfirmadaAvisaConTodosLosCampos() {
        Turno t = crear(a, "10:00", false);
        TenantContext.ejecutarCon(a.consultorio(), () -> turnos.cancelar(t.getId(), CanceladoPor.CONSULTORIO));

        assertThat(avisos.recibidos()).singleElement().satisfies(av -> {
            assertThat(av.consultorioId()).isEqualTo(a.consultorio());
            assertThat(av.turnoId()).isEqualTo(t.getId());
            assertThat(av.sillonId()).isEqualTo(a.sillon());
            assertThat(av.pacienteId()).isEqualTo(a.paciente());
            assertThat(av.prestacionId()).isEqualTo(a.consulta());
            assertThat(av.inicio()).isEqualTo(z("10:00"));
            assertThat(av.fin()).isEqualTo(z("10:30"));
            assertThat(av.esSobreturno()).isFalse();
            assertThat(av.motivo()).isEqualTo(TurnoEstado.CANCELADO);
        });
    }

    @Test
    void cancelacionRevertidaNoAvisaYElTurnoSigueReservado() {
        Turno t = crear(a, "10:00", false);
        assertThatThrownBy(() -> TenantContext.ejecutarCon(a.consultorio(), () -> tx.execute(status -> {
            turnos.cancelar(t.getId(), CanceladoPor.CONSULTORIO);
            throw new IllegalStateException("falla después de cancelar");
        }))).isInstanceOf(IllegalStateException.class);

        assertThat(avisos.recibidos()).isEmpty();
        assertThat(estado(t.getId())).isEqualTo("RESERVADO");
    }

    @Test
    void confirmacionNoAvisa() {
        Turno t = crear(a, "10:00", false);
        TenantContext.ejecutarCon(a.consultorio(), () -> turnos.confirmar(t.getId()));
        assertThat(avisos.recibidos()).isEmpty();
    }

    @Test
    void sobreturnoCanceladoAvisaComoSobreturno() {
        Turno t = crear(a, "10:00", true);
        TenantContext.ejecutarCon(a.consultorio(), () -> turnos.cancelar(t.getId(), CanceladoPor.PACIENTE));
        assertThat(avisos.recibidos()).singleElement().satisfies(av -> assertThat(av.esSobreturno()).isTrue());
    }
}
