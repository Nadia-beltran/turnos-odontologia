package ar.turnos.agenda;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.Test;

import ar.turnos.consultorio.HorarioAtencion;

/** Spec "availability": casos de borde del cálculo puro (sin base de datos). Lunes 2030-01-07, Buenos Aires = UTC-3. */
class CalculadorDisponibilidadTest {

    private static final ZoneId BA = ZoneId.of("America/Argentina/Buenos_Aires");
    private static final LocalDate LUNES = LocalDate.of(2030, 1, 7);
    private static final Instant AHORA = Instant.parse("2030-01-01T00:00:00Z");

    /** Hora local de Buenos Aires del lunes como instante UTC. */
    private static Instant ba(String hhmm) {
        return LUNES.atTime(LocalTime.parse(hhmm)).atZone(BA).toInstant();
    }

    private static HorarioAtencion franja(int dia, String desde, String hasta) {
        return new HorarioAtencion(dia, LocalTime.parse(desde), LocalTime.parse(hasta));
    }

    private static List<Instant> calcular(List<HorarioAtencion> franjas, List<Intervalo> bloqueos, List<Intervalo> turnos,
            int duracionMin) {
        return CalculadorDisponibilidad.calcular(BA, franjas, bloqueos, turnos, duracionMin, LUNES, LUNES, AHORA, 0, 60);
    }

    private static List<Instant> libre(String desde, String hasta, int duracionMin) {
        return calcular(List.of(franja(1, desde, hasta)), List.of(), List.of(), duracionMin);
    }

    @Test
    void franjaLibreOfreceDesdeElInicioHastaQueElTurnoEntraCompleto() {
        List<Instant> r = libre("09:00", "12:00", 30);
        assertThat(r).hasSize(11).first().isEqualTo(ba("09:00"));
        assertThat(r).last().isEqualTo(ba("11:30"));
        assertThat(r).doesNotContain(ba("11:45"));
    }

    @Test
    void duracionMayorQueLaFranjaNoOfreceNada() {
        assertThat(libre("09:00", "09:30", 45)).isEmpty();
    }

    @Test
    void unTurnoQueTerminaJustoAlFinDeLaFranjaEntra() {
        assertThat(libre("09:00", "10:00", 60)).containsExactly(ba("09:00"));
    }

    @Test
    void losPasosSonDe15MinutosDesdeElInicioDeLaFranja() {
        assertThat(libre("09:10", "10:00", 15)).containsExactly(ba("09:10"), ba("09:25"), ba("09:40"));
    }

    @Test
    void franjasPartidasNoOfrecenElCorteNiCruzanlo() {
        List<Instant> r = calcular(List.of(franja(1, "09:00", "12:00"), franja(1, "15:00", "18:00")), List.of(), List.of(), 30);
        assertThat(r).contains(ba("11:30"), ba("15:00")).doesNotContain(ba("11:45"), ba("12:00"), ba("14:45"));
        assertThat(r).isSorted();
    }

    @Test
    void otroDiaDeLaSemanaNoAporta() {
        assertThat(calcular(List.of(franja(2, "09:00", "12:00")), List.of(), List.of(), 30)).isEmpty();
    }

    @Test
    void bloqueoParcialQuitaLosInicioQueSeSuperponen() {
        List<Instant> r = calcular(List.of(franja(1, "09:00", "12:00")), List.of(new Intervalo(ba("10:00"), ba("11:00"))),
                List.of(), 30);
        assertThat(r).contains(ba("09:30"), ba("11:00")).doesNotContain(ba("09:45"), ba("10:00"), ba("10:45"));
    }

    @Test
    void bloqueoQueCubreTodoElDiaNoDejaNada() {
        assertThat(calcular(List.of(franja(1, "09:00", "12:00")), List.of(new Intervalo(ba("00:00"), ba("23:59"))), List.of(), 30))
                .isEmpty();
    }

    @Test
    void turnoActivoOcupaSuHorarioYElBordeNoCuenta() {
        List<Instant> r = calcular(List.of(franja(1, "09:00", "11:00")), List.of(),
                List.of(new Intervalo(ba("09:30"), ba("10:00"))), 30);
        assertThat(r).containsExactly(ba("09:00"), ba("10:00"), ba("10:15"), ba("10:30"));
    }

    @Test
    void sinTurnosElHorarioLiberadoVuelveAOfrecerse() {
        assertThat(calcular(List.of(franja(1, "09:00", "10:00")), List.of(), List.of(), 30)).contains(ba("09:30"));
    }

    @Test
    void anticipacionMinimaDescartaLosInicioAnteriores() {
        Instant ahora = ba("09:00");
        List<Instant> r = CalculadorDisponibilidad.calcular(BA, List.of(franja(1, "09:00", "11:00")), List.of(), List.of(), 30, LUNES,
                LUNES, ahora, 60, 60);
        assertThat(r).first().isEqualTo(ba("10:00"));
        assertThat(r).doesNotContain(ba("09:45"));
    }

    @Test
    void horizonteDescartaLosInicioPosteriores() {
        Instant ahora = LUNES.minusDays(10).atTime(12, 0).atZone(BA).toInstant(); // el límite de 10 días cae el lunes 12:00
        assertThat(CalculadorDisponibilidad.calcular(BA, List.of(franja(1, "09:00", "10:00")), List.of(), List.of(), 30, LUNES, LUNES,
                ahora, 0, 10)).containsExactly(ba("09:00"), ba("09:15"), ba("09:30"));
        assertThat(CalculadorDisponibilidad.calcular(BA, List.of(franja(1, "09:00", "10:00")), List.of(), List.of(), 30, LUNES, LUNES,
                ahora, 0, 9)).isEmpty();
    }

    @Test
    void horaLocalSeConvierteAUtc() {
        assertThat(libre("09:00", "10:00", 60)).containsExactly(Instant.parse("2030-01-07T12:00:00Z"));
    }

    @Test
    void franjaNocturnaCaeEnElDiaUtcSiguiente() {
        List<Instant> r = libre("22:00", "23:30", 30);
        assertThat(r).first().isEqualTo(Instant.parse("2030-01-08T01:00:00Z"));
        assertThat(r).hasSize(5);
    }

    @Test
    void rangoInvertidoNoOfreceNada() {
        assertThat(CalculadorDisponibilidad.calcular(BA, List.of(franja(1, "09:00", "12:00")), List.of(), List.of(), 30, LUNES,
                LUNES.minusDays(1), AHORA, 0, 60)).isEmpty();
    }

    @Test
    void diaConCambioDeHorarioDeVeranoUsaTiempoReal() {
        ZoneId madrid = ZoneId.of("Europe/Madrid");
        LocalDate domingo = LocalDate.of(2030, 3, 31); // 02:00 -> 03:00
        List<Instant> r = CalculadorDisponibilidad.calcular(madrid, List.of(franja(7, "01:00", "04:00")), List.of(), List.of(), 60,
                domingo, domingo, Instant.parse("2030-03-20T00:00:00Z"), 0, 60);
        assertThat(r).containsExactly(Instant.parse("2030-03-31T00:00:00Z"), Instant.parse("2030-03-31T00:15:00Z"),
                Instant.parse("2030-03-31T00:30:00Z"), Instant.parse("2030-03-31T00:45:00Z"),
                Instant.parse("2030-03-31T01:00:00Z"));
    }
}
