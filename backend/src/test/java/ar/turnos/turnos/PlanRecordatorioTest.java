package ar.turnos.turnos;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.ZoneId;

import org.junit.jupiter.api.Test;

/** C-15 D6: cuándo sale el recordatorio y hasta cuándo se puede cancelar (sin base, con el reloj como parámetro). */
class PlanRecordatorioTest {

    private static final Instant INICIO = Instant.parse("2030-03-12T12:00:00Z");
    private static final ZoneId BUENOS_AIRES = ZoneId.of("America/Argentina/Buenos_Aires");

    @Test
    void conTurnoAMasDeLasHorasConfiguradasSaleEseInstanteAntes() {
        Instant ahora = INICIO.minusSeconds(3 * 24 * 3600);
        assertThat(PlanRecordatorio.programadaPara(INICIO, 48, ahora)).contains(INICIO.minusSeconds(48 * 3600));
    }

    @Test
    void conElMinimoDe25HorasTambienSale() {
        Instant ahora = INICIO.minusSeconds(40 * 3600);
        assertThat(PlanRecordatorio.programadaPara(INICIO, 25, ahora)).contains(INICIO.minusSeconds(25 * 3600));
    }

    @Test
    void reservadoConMenosAntelacionQueLasHorasConfiguradasNoSale() {
        Instant ahora = INICIO.minusSeconds(30 * 3600);
        assertThat(PlanRecordatorio.programadaPara(INICIO, 48, ahora)).isEmpty();
    }

    @Test
    void siElInstanteCoincideConAhoraTampocoSale() {
        Instant ahora = INICIO.minusSeconds(48 * 3600);
        assertThat(PlanRecordatorio.programadaPara(INICIO, 48, ahora)).isEmpty();
    }

    @Test
    void elLimiteDeCancelacionSeMuestraEnLaZonaDelConsultorio() {
        // 12:00 UTC = 09:00 en Buenos Aires; 24 h antes es el lunes 11 de marzo a las 09:00 locales.
        PlanRecordatorio.Limite limite = PlanRecordatorio.limite(INICIO, BUENOS_AIRES);
        assertThat(limite.fecha()).isEqualTo("lunes 11 de marzo");
        assertThat(limite.hora()).isEqualTo("09:00");
    }

    @Test
    void laZonaPuedeCambiarElDiaDelLimite() {
        // 02:30 UTC del día 12 = 23:30 del día 11 en Buenos Aires; el límite cae el 10 a las 23:30 locales.
        PlanRecordatorio.Limite limite = PlanRecordatorio.limite(Instant.parse("2030-03-12T02:30:00Z"), BUENOS_AIRES);
        assertThat(limite.fecha()).isEqualTo("domingo 10 de marzo");
        assertThat(limite.hora()).isEqualTo("23:30");
    }
}
