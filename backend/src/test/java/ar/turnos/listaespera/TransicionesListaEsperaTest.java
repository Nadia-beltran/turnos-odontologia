package ar.turnos.listaespera;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import org.junit.jupiter.api.Test;

/** Transiciones de estado de inscripción y oferta (design D1, RN-LE-04); sin base de datos. */
class TransicionesListaEsperaTest {

    private static InscripcionEspera inscripcion() {
        return new InscripcionEspera(UUID.randomUUID(), null, LocalDate.parse("2026-12-02"), LocalDate.parse("2026-12-20"), "h");
    }

    private static OfertaHueco oferta() {
        Instant inicio = Instant.parse("2026-12-03T13:00:00Z");
        return new OfertaHueco(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), inicio, inicio.plusSeconds(1800), inicio);
    }

    @Test
    void inscripcionActivaPuedeAsignarseCancelarseOVencer() {
        InscripcionEspera a = inscripcion();
        a.asignar();
        InscripcionEspera c = inscripcion();
        c.cancelar();
        InscripcionEspera v = inscripcion();
        v.vencer();

        assertThat(a.getEstado()).isEqualTo(EstadoInscripcion.ASIGNADA);
        assertThat(c.getEstado()).isEqualTo(EstadoInscripcion.CANCELADA);
        assertThat(v.getEstado()).isEqualTo(EstadoInscripcion.VENCIDA);
    }

    @Test
    void inscripcionQueNoEstaActivaNoCambia() {
        InscripcionEspera i = inscripcion();
        i.cancelar();

        assertThatThrownBy(i::asignar).isInstanceOf(TransicionListaEsperaException.class);
        assertThatThrownBy(i::cancelar).isInstanceOf(TransicionListaEsperaException.class);
        assertThatThrownBy(i::vencer).isInstanceOf(TransicionListaEsperaException.class);
        assertThat(i.getEstado()).isEqualTo(EstadoInscripcion.CANCELADA);
    }

    @Test
    void ofertaAbiertaPuedeTomarseAnularseOExpirar() {
        OfertaHueco t = oferta();
        UUID turno = UUID.randomUUID();
        t.tomar(turno);
        OfertaHueco a = oferta();
        a.anular();
        OfertaHueco e = oferta();
        e.expirar();

        assertThat(t.getEstado()).isEqualTo(EstadoOferta.TOMADA);
        assertThat(t.getTurnoAsignadoId()).isEqualTo(turno);
        assertThat(a.getEstado()).isEqualTo(EstadoOferta.ANULADA);
        assertThat(e.getEstado()).isEqualTo(EstadoOferta.EXPIRADA);
    }

    @Test
    void ofertaQueNoEstaAbiertaNoCambiaNiPierdeSuTurno() {
        OfertaHueco o = oferta();
        UUID turno = UUID.randomUUID();
        o.tomar(turno);

        assertThatThrownBy(() -> o.tomar(UUID.randomUUID())).isInstanceOf(TransicionListaEsperaException.class);
        assertThatThrownBy(o::anular).isInstanceOf(TransicionListaEsperaException.class);
        assertThatThrownBy(o::expirar).isInstanceOf(TransicionListaEsperaException.class);
        assertThat(o.getEstado()).isEqualTo(EstadoOferta.TOMADA);
        assertThat(o.getTurnoAsignadoId()).isEqualTo(turno);
    }

    @Test
    void elEnvioRegistraSoloLaPrimeraAceptacion() {
        OfertaEnvio e = new OfertaEnvio(UUID.randomUUID(), UUID.randomUUID(), "h", Instant.parse("2026-12-01T12:00:00Z"));
        Instant primera = Instant.parse("2026-12-01T13:00:00Z");
        e.aceptar(primera);
        e.aceptar(Instant.parse("2026-12-01T14:00:00Z"));

        assertThat(e.getAceptadoAt()).isEqualTo(primera);
    }
}
