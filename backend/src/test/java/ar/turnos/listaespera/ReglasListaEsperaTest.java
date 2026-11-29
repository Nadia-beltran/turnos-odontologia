package ar.turnos.listaespera;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import org.junit.jupiter.api.Test;

/** Spec waitlist, "Rango y prestación válidos en la inscripción": bordes sin base de datos. */
class ReglasListaEsperaTest {

    private static final LocalDate HOY = LocalDate.parse("2026-12-01");
    private static final ZoneId BA = ZoneId.of("America/Argentina/Buenos_Aires");

    private static boolean valido(String desde, String hasta) {
        return ReglasListaEspera.rangoValido(LocalDate.parse(desde), LocalDate.parse(hasta), HOY, 60);
    }

    @Test
    void hoyEsValido() {
        assertThat(valido("2026-12-01", "2026-12-01")).isTrue();
    }

    @Test
    void elUltimoDiaDelHorizonteEsValidoYElSiguienteNo() {
        assertThat(valido("2026-12-02", "2027-01-30")).isTrue();
        assertThat(valido("2026-12-02", "2027-01-31")).isFalse();
    }

    @Test
    void rangoInvertidoOEnElPasadoNoEsValido() {
        assertThat(valido("2026-12-10", "2026-12-09")).isFalse();
        assertThat(valido("2026-11-30", "2026-12-05")).isFalse();
    }

    @Test
    void hoyDependeDeLaZonaDelConsultorio() {
        Instant madrugadaUtc = Instant.parse("2026-12-02T02:00:00Z");

        assertThat(ReglasListaEspera.hoy(madrugadaUtc, BA)).isEqualTo(LocalDate.parse("2026-12-01"));
        assertThat(ReglasListaEspera.hoy(madrugadaUtc, ZoneId.of("UTC"))).isEqualTo(LocalDate.parse("2026-12-02"));
    }

    @Test
    void indicaElCampoQueFalla() {
        assertThat(ReglasListaEspera.campoInvalido(LocalDate.parse("2026-12-02"), LocalDate.parse("2027-02-15"), HOY, 60))
                .isEqualTo("fechaHasta");
        assertThat(ReglasListaEspera.campoInvalido(LocalDate.parse("2026-11-30"), LocalDate.parse("2026-12-05"), HOY, 60))
                .isEqualTo("fechaDesde");
        assertThat(ReglasListaEspera.campoInvalido(LocalDate.parse("2026-12-10"), LocalDate.parse("2026-12-09"), HOY, 60))
                .isEqualTo("fechaDesde");
        assertThat(ReglasListaEspera.campoInvalido(LocalDate.parse("2026-12-02"), LocalDate.parse("2026-12-09"), HOY, 60)).isNull();
    }
}
