package ar.turnos.turnos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import static ar.turnos.turnos.TurnoEstado.*;

class TurnoEstadoTest {

    private static final Instant INICIO = Instant.parse("2026-12-01T13:00:00Z");

    private static Set<TurnoEstado> destinos(TurnoEstado desde) {
        Set<TurnoEstado> r = EnumSet.noneOf(TurnoEstado.class);
        for (TurnoEstado d : values()) {
            if (desde.puedePasarA(d)) {
                r.add(d);
            }
        }
        return r;
    }

    @Test
    void tablaCompletaDeRnTu01() {
        assertThat(destinos(RESERVADO)).containsExactlyInAnyOrder(CONFIRMADO, CANCELADO, REPROGRAMADO, ATENDIDO, AUSENTE);
        assertThat(destinos(CONFIRMADO)).containsExactlyInAnyOrder(CANCELADO, REPROGRAMADO, ATENDIDO, AUSENTE);
        assertThat(destinos(ATENDIDO)).containsExactly(AUSENTE);
        assertThat(destinos(AUSENTE)).containsExactly(ATENDIDO);
        assertThat(destinos(CANCELADO)).isEmpty();
        assertThat(destinos(REPROGRAMADO)).isEmpty();
    }

    private static Turno turno() {
        return new Turno(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), INICIO, INICIO.plusSeconds(1800),
                OrigenTurno.CONSULTORIO, false, null);
    }

    @Test
    void confirmarEsIdempotente() {
        Turno t = turno();
        assertThat(t.confirmar()).isTrue();
        assertThat(t.confirmar()).isFalse();
        assertThat(t.getEstado()).isEqualTo(CONFIRMADO);
    }

    @Test
    void cancelarGuardaQuienYCuando() {
        Turno t = turno();
        t.confirmar();
        t.cancelar(CanceladoPor.PACIENTE, INICIO.minusSeconds(86400));
        assertThat(t.getEstado()).isEqualTo(CANCELADO);
        assertThat(t.getCanceladoPor()).isEqualTo(CanceladoPor.PACIENTE);
        assertThat(t.getCanceladoAt()).isEqualTo(INICIO.minusSeconds(86400));
    }

    @Test
    void estadosFinalesNoTienenSalida() {
        Turno cancelado = turno();
        cancelado.cancelar(CanceladoPor.CONSULTORIO, INICIO);
        assertThatThrownBy(cancelado::confirmar).isInstanceOf(TransicionInvalidaException.class);
        assertThatThrownBy(cancelado::marcarReprogramado).isInstanceOf(TransicionInvalidaException.class);
        assertThat(cancelado.getEstado()).isEqualTo(CANCELADO);

        Turno reprogramado = turno();
        reprogramado.marcarReprogramado();
        assertThatThrownBy(reprogramado::marcarReprogramado).isInstanceOf(TransicionInvalidaException.class);
        assertThatThrownBy(() -> reprogramado.cancelar(CanceladoPor.SISTEMA, INICIO)).isInstanceOf(TransicionInvalidaException.class);
        assertThat(reprogramado.getEstado()).isEqualTo(REPROGRAMADO);
    }

    @Test
    void asistenciaUnMinutoAntesSeRechazaYEnElInstanteDeInicioSeAcepta() {
        Turno t = turno();
        assertThatThrownBy(() -> t.registrarAsistencia(AUSENTE, INICIO.minusSeconds(60)))
                .isInstanceOf(TransicionInvalidaException.class);
        assertThat(t.getEstado()).isEqualTo(RESERVADO);

        t.registrarAsistencia(ATENDIDO, INICIO);
        assertThat(t.getEstado()).isEqualTo(ATENDIDO);
    }

    @Test
    void atendidoNoSeCancelaYSeCorrigeAAusenteYViceversa() {
        Turno t = turno();
        t.registrarAsistencia(ATENDIDO, INICIO.plusSeconds(600));
        assertThatThrownBy(() -> t.cancelar(CanceladoPor.CONSULTORIO, INICIO)).isInstanceOf(TransicionInvalidaException.class);
        assertThat(t.getEstado()).isEqualTo(ATENDIDO);

        t.corregirAsistencia(AUSENTE);
        assertThat(t.getEstado()).isEqualTo(AUSENTE);
        t.corregirAsistencia(ATENDIDO);
        assertThat(t.getEstado()).isEqualTo(ATENDIDO);
        assertThatThrownBy(() -> t.corregirAsistencia(ATENDIDO)).isInstanceOf(TransicionInvalidaException.class);
    }

    @Test
    void corregirSoloDesdeAsistencia() {
        assertThatThrownBy(() -> turno().corregirAsistencia(ATENDIDO)).isInstanceOf(TransicionInvalidaException.class);
    }
}
