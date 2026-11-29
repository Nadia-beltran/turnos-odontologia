package ar.turnos.consultorio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/** Transiciones de plan y estado que usa la administración (C-23 D2). Datos ficticios. */
class ConsultorioTransicionesTest {

    private static Consultorio en(EstadoConsultorio estado) {
        return new Consultorio("Consultorio Ficticio", "ficticio", "contacto@ejemplo.test", estado);
    }

    @Test
    void suspenderYReactivarVanEntreActivoYSuspendido() {
        Consultorio c = en(EstadoConsultorio.ACTIVO);

        c.suspender();
        assertThat(c.getEstado()).isEqualTo(EstadoConsultorio.SUSPENDIDO);

        c.reactivar();
        assertThat(c.getEstado()).isEqualTo(EstadoConsultorio.ACTIVO);
    }

    @Test
    void suspenderExigeActivoYReactivarExigeSuspendido() {
        assertThatThrownBy(() -> en(EstadoConsultorio.PENDIENTE_VERIFICACION).suspender())
                .isInstanceOf(TransicionConsultorioInvalidaException.class);
        assertThatThrownBy(() -> en(EstadoConsultorio.SUSPENDIDO).suspender())
                .isInstanceOf(TransicionConsultorioInvalidaException.class);
        assertThatThrownBy(() -> en(EstadoConsultorio.PENDIENTE_VERIFICACION).reactivar())
                .isInstanceOf(TransicionConsultorioInvalidaException.class);
        assertThatThrownBy(() -> en(EstadoConsultorio.ACTIVO).reactivar())
                .isInstanceOf(TransicionConsultorioInvalidaException.class);
    }

    @Test
    void unaTransicionInvalidaNoCambiaElEstado() {
        Consultorio c = en(EstadoConsultorio.PENDIENTE_VERIFICACION);

        assertThatThrownBy(c::suspender).isInstanceOf(TransicionConsultorioInvalidaException.class);

        assertThat(c.getEstado()).isEqualTo(EstadoConsultorio.PENDIENTE_VERIFICACION);
    }

    @Test
    void cambiarPlanVaDeUnPlanAlOtro() {
        Consultorio c = en(EstadoConsultorio.ACTIVO);

        c.cambiarPlan(PlanConsultorio.PAGO);
        assertThat(c.getPlan()).isEqualTo(PlanConsultorio.PAGO);

        c.cambiarPlan(PlanConsultorio.GRATUITO);
        assertThat(c.getPlan()).isEqualTo(PlanConsultorio.GRATUITO);
    }
}
