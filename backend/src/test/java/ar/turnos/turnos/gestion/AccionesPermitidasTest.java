package ar.turnos.turnos.gestion;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;

import ar.turnos.turnos.TurnoEstado;

/** C-15 D3: qué puede hacer el paciente según el estado del turno y cuánto falta. */
class AccionesPermitidasTest {

    private static final Instant INICIO = Instant.parse("2030-03-10T12:00:00Z");

    private static Instant faltan(Duration d) {
        return INICIO.minus(d);
    }

    @Test
    void conMasDe24HorasPuedeHacerTodo() {
        AccionesPermitidas a = AccionesPermitidas.de(TurnoEstado.RESERVADO, INICIO, faltan(Duration.ofDays(3)));
        assertThat(a).isEqualTo(new AccionesPermitidas(true, true, true));
        assertThat(AccionesPermitidas.de(TurnoEstado.CONFIRMADO, INICIO, faltan(Duration.ofHours(25))))
                .isEqualTo(new AccionesPermitidas(true, true, true));
    }

    @Test
    void con23HorasSoloPuedeConfirmar() {
        assertThat(AccionesPermitidas.de(TurnoEstado.CONFIRMADO, INICIO, faltan(Duration.ofHours(23))))
                .isEqualTo(new AccionesPermitidas(true, false, false));
    }

    @Test
    void exactamente24HorasSoloPuedeConfirmar() {
        assertThat(AccionesPermitidas.de(TurnoEstado.RESERVADO, INICIO, faltan(Duration.ofHours(24))))
                .isEqualTo(new AccionesPermitidas(true, false, false));
    }

    @Test
    void unTurnoCanceladoNoTieneNingunaAccion() {
        assertThat(AccionesPermitidas.de(TurnoEstado.CANCELADO, INICIO, faltan(Duration.ofDays(3))))
                .isEqualTo(new AccionesPermitidas(false, false, false));
    }

    @Test
    void reprogramadoYAtendidoTampocoTienenAcciones() {
        for (TurnoEstado e : new TurnoEstado[] { TurnoEstado.REPROGRAMADO, TurnoEstado.ATENDIDO, TurnoEstado.AUSENTE }) {
            assertThat(AccionesPermitidas.de(e, INICIO, faltan(Duration.ofDays(3))))
                    .isEqualTo(new AccionesPermitidas(false, false, false));
        }
    }

    @Test
    void despuesDelInicioNoPuedeConfirmar() {
        assertThat(AccionesPermitidas.de(TurnoEstado.RESERVADO, INICIO, INICIO.plusSeconds(1)))
                .isEqualTo(new AccionesPermitidas(false, false, false));
    }
}
