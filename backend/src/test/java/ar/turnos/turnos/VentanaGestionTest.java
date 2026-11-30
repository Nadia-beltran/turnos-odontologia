package ar.turnos.turnos;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;

/** C-15 D3: la regla de 24 h comparada en UTC, con el reloj como parámetro. */
class VentanaGestionTest {

    private static final Instant INICIO = Instant.parse("2030-03-10T12:00:00Z"); // 09:00 en Buenos Aires

    @Test
    void con24HorasYUnMinutoPermite() {
        assertThat(VentanaGestion.permiteModificar(INICIO, INICIO.minus(Duration.ofHours(24)).minusSeconds(60))).isTrue();
    }

    @Test
    void exactamente24HorasNoPermite() {
        assertThat(VentanaGestion.permiteModificar(INICIO, INICIO.minus(Duration.ofHours(24)))).isFalse();
    }

    @Test
    void con23HorasNoPermite() {
        assertThat(VentanaGestion.permiteModificar(INICIO, INICIO.minus(Duration.ofHours(23)))).isFalse();
    }

    @Test
    void despuesDelInicioNoPermite() {
        assertThat(VentanaGestion.permiteModificar(INICIO, INICIO.plusSeconds(1))).isFalse();
    }

    @Test
    void casoBuenosAiresElDia9A1030LocalYaNoPermiteUnTurnoDelDia10A1000Local() {
        // Turno del día 10 a las 09:00 locales (12:00Z); el día 9 a las 09:30 locales (12:30Z) el límite ya pasó.
        assertThat(VentanaGestion.permiteModificar(INICIO, Instant.parse("2030-03-09T12:30:00Z"))).isFalse();
        // A las 08:59 locales del día 9 (11:59Z) todavía se puede.
        assertThat(VentanaGestion.permiteModificar(INICIO, Instant.parse("2030-03-09T11:59:00Z"))).isTrue();
    }
}
