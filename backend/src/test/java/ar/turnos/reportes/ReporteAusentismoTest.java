package ar.turnos.reportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class ReporteAusentismoTest {

    private static final LocalDate DIC_1 = LocalDate.of(2026, 12, 1);
    private static final LocalDate DIC_31 = LocalDate.of(2026, 12, 31);
    private static final ZoneId BUENOS_AIRES = ZoneId.of("America/Argentina/Buenos_Aires");

    @Test
    void laTasaEsAusentesSobreAtendidosMasAusentes() {
        var r = ReporteAusentismo.de(DIC_1, DIC_31, 3, 1, new ReporteAusentismo.Cancelados(2, 1, 0), 2, 1);

        assertThat(r.tasaAusentismo()).isEqualTo(0.25);
        assertThat(r.atendidos()).isEqualTo(3);
        assertThat(r.cancelados().paciente()).isEqualTo(2);
    }

    @Test
    void sinTurnosVencidosLaTasaEsNula() {
        var r = ReporteAusentismo.de(DIC_1, DIC_31, 0, 0, new ReporteAusentismo.Cancelados(4, 0, 0), 0, 0);

        assertThat(r.tasaAusentismo()).isNull();
    }

    @Test
    void elPeriodoVaDeLaMedianocheLocalDelPrimerDiaALaDelDiaSiguienteAlUltimo() {
        var p = Periodo.de(DIC_1, DIC_31, BUENOS_AIRES, 366);

        assertThat(p.desde()).isEqualTo(Instant.parse("2026-12-01T03:00:00Z"));
        assertThat(p.hasta()).isEqualTo(Instant.parse("2027-01-01T03:00:00Z"));
    }

    @Test
    void unSoloDiaEsValido() {
        var p = Periodo.de(DIC_1, DIC_1, ZoneId.of("UTC"), 1);

        assertThat(p.hasta()).isEqualTo(Instant.parse("2026-12-02T00:00:00Z"));
    }

    @Test
    void rangoInvertidoEs400() {
        assertThatThrownBy(() -> Periodo.de(DIC_31, DIC_1, BUENOS_AIRES, 366))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode().value()).isEqualTo(400));
    }

    @Test
    void rangoMasLargoQueElTopeEs400() {
        assertThatThrownBy(() -> Periodo.de(DIC_1, DIC_1.plusDays(92), BUENOS_AIRES, 92))
                .isInstanceOf(ResponseStatusException.class);
        assertThat(Periodo.de(DIC_1, DIC_1.plusDays(91), BUENOS_AIRES, 92)).isNotNull();
    }
}
