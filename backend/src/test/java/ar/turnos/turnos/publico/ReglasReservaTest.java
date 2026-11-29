package ar.turnos.turnos.publico;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.Test;

import ar.turnos.consultorio.EstadoConsultorio;
import ar.turnos.consultorio.PlanConsultorio;

class ReglasReservaTest {

    @Test
    void apellidoIgnoraMayusculasTildesYEspacios() {
        assertThat(ReglasReserva.apellidoIgual("Gómez", "GOMEZ")).isTrue();
        assertThat(ReglasReserva.apellidoIgual("Gómez", "  gomez ")).isTrue();
        assertThat(ReglasReserva.apellidoIgual("De   la Cruz", "de la cruz")).isTrue();
    }

    @Test
    void apellidoDistintoNoCoincide() {
        assertThat(ReglasReserva.apellidoIgual("Gómez", "Pérez")).isFalse();
        assertThat(ReglasReserva.apellidoIgual("Gómez", "Gomezz")).isFalse();
    }

    @Test
    void aceptaReservasSoloActivoYDentroDelLimiteDelPlanGratuito() {
        assertThat(ReglasReserva.aceptaReservas(EstadoConsultorio.ACTIVO, PlanConsultorio.GRATUITO, 99, 100)).isTrue();
        assertThat(ReglasReserva.aceptaReservas(EstadoConsultorio.ACTIVO, PlanConsultorio.GRATUITO, 100, 100)).isFalse();
        assertThat(ReglasReserva.aceptaReservas(EstadoConsultorio.SUSPENDIDO, PlanConsultorio.GRATUITO, 0, 100)).isFalse();
        assertThat(ReglasReserva.aceptaReservas(EstadoConsultorio.PENDIENTE_VERIFICACION, PlanConsultorio.PAGO, 0, 100)).isFalse();
    }

    @Test
    void planPagoNoTieneLimite() {
        assertThat(ReglasReserva.aceptaReservas(EstadoConsultorio.ACTIVO, PlanConsultorio.PAGO, 100_000, 100)).isTrue();
    }

    @Test
    void inicioDelMesEsLocalDelConsultorio() {
        ZoneId ba = ZoneId.of("America/Argentina/Buenos_Aires");
        // 2026-12-01T01:00Z es el 30/11 22:00 local: el mes es noviembre
        assertThat(ReglasReserva.inicioDelMes(Instant.parse("2026-12-01T01:00:00Z"), ba))
                .isEqualTo(Instant.parse("2026-11-01T03:00:00Z"));
        assertThat(ReglasReserva.inicioDelMes(Instant.parse("2026-12-15T12:00:00Z"), ba))
                .isEqualTo(Instant.parse("2026-12-01T03:00:00Z"));
    }

    @Test
    void rangoValidoHastaTreintaYUnDias() {
        LocalDate d = LocalDate.of(2026, 12, 1);
        assertThat(ReglasReserva.rangoValido(d, d)).isTrue();
        assertThat(ReglasReserva.rangoValido(d, d.plusDays(30))).isTrue();
        assertThat(ReglasReserva.rangoValido(d, d.plusDays(31))).isFalse();
        assertThat(ReglasReserva.rangoValido(d, d.minusDays(1))).isFalse();
    }

    @Test
    void alternativasExcluyenElPedidoYSeLimitanACinco() {
        Instant pedido = Instant.parse("2026-12-02T12:00:00Z");
        List<Instant> libres = java.util.stream.IntStream.range(0, 8).mapToObj(i -> pedido.plusSeconds(900L * i)).toList();
        List<Instant> alt = ReglasReserva.alternativas(libres, pedido, 5);
        assertThat(alt).hasSize(5).doesNotContain(pedido).first().isEqualTo(pedido.plusSeconds(900));
        assertThat(ReglasReserva.alternativas(List.of(pedido), pedido, 5)).isEmpty();
    }
}
