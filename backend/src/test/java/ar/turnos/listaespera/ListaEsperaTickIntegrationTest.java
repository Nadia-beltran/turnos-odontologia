package ar.turnos.listaespera;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Spec waitlist, "Vencimiento periódico de ofertas e inscripciones": las dos tareas del tick, con el reloj fijo. */
class ListaEsperaTickIntegrationTest extends AbstractListaEsperaTest {

    @Autowired
    ExpirarOfertasTarea expirar;

    @Autowired
    VencerInscripcionesTarea vencer;

    private UUID ofertaDe(Clinica c, int dias, String estado, Instant expira) {
        Instant inicio = Instant.parse("2026-12-03T13:00:00Z").plusSeconds(86_400L * dias);
        return oferta(c, turno(c, c.paciente(), inicio, "CANCELADO", false), inicio, estado, expira);
    }

    private String estadoOferta(UUID id) {
        return jdbc.queryForObject("select estado from oferta_hueco where id = ?", String.class, id);
    }

    private String estadoInscripcion(UUID id) {
        return jdbc.queryForObject("select estado from inscripcion_espera where id = ?", String.class, id);
    }

    @Test
    void ofertaVencidaExpiraYVigenteOTomadaNoCambian() {
        reloj.fijar(Instant.parse("2026-12-03T12:05:00Z"));
        UUID vencida = ofertaDe(a, 0, "ABIERTA", Instant.parse("2026-12-03T12:00:00Z"));
        UUID vigente = ofertaDe(a, 1, "ABIERTA", Instant.parse("2026-12-04T12:00:00Z"));
        UUID tomada = ofertaDe(a, 2, "TOMADA", Instant.parse("2026-12-03T12:00:00Z"));

        expirar.ejecutar();

        assertThat(estadoOferta(vencida)).isEqualTo("EXPIRADA");
        assertThat(estadoOferta(vigente)).isEqualTo("ABIERTA");
        assertThat(estadoOferta(tomada)).isEqualTo("TOMADA");
    }

    @Test
    void tickRepetidoNoCambiaNada() {
        reloj.fijar(Instant.parse("2026-12-03T12:05:00Z"));
        UUID vencida = ofertaDe(a, 0, "ABIERTA", Instant.parse("2026-12-03T12:00:00Z"));
        UUID inscripcion = inscripcion(a.consultorio(), paciente(a.consultorio(), dniNuevo()), "2026-12-01", "2026-12-02");

        expirar.ejecutar();
        vencer.ejecutar();
        Timestamp ofertaTocada = jdbc.queryForObject("select updated_at from oferta_hueco where id = ?", Timestamp.class, vencida);
        Timestamp inscripcionTocada = jdbc.queryForObject("select updated_at from inscripcion_espera where id = ?", Timestamp.class, inscripcion);
        expirar.ejecutar();
        vencer.ejecutar();

        assertThat(estadoOferta(vencida)).isEqualTo("EXPIRADA");
        assertThat(estadoInscripcion(inscripcion)).isEqualTo("VENCIDA");
        assertThat(jdbc.queryForObject("select updated_at from oferta_hueco where id = ?", Timestamp.class, vencida)).isEqualTo(ofertaTocada);
        assertThat(jdbc.queryForObject("select updated_at from inscripcion_espera where id = ?", Timestamp.class, inscripcion))
                .isEqualTo(inscripcionTocada);
    }

    @Test
    void ofertasVencidasDeVariosConsultorios() {
        reloj.fijar(Instant.parse("2026-12-03T12:05:00Z"));
        UUID deA = ofertaDe(a, 0, "ABIERTA", Instant.parse("2026-12-03T12:00:00Z"));
        UUID deB = ofertaDe(b, 0, "ABIERTA", Instant.parse("2026-12-03T12:00:00Z"));

        expirar.ejecutar();

        assertThat(estadoOferta(deA)).isEqualTo("EXPIRADA");
        assertThat(estadoOferta(deB)).isEqualTo("EXPIRADA");
    }

    @Test
    void inscripcionVencidaSegunLaZonaDelConsultorio() {
        UUID activa = inscripcion(a.consultorio(), paciente(a.consultorio(), dniNuevo()), "2026-12-01", "2026-12-01");
        UUID vigente = inscripcion(a.consultorio(), paciente(a.consultorio(), dniNuevo()), "2026-12-01", "2026-12-02");
        UUID asignada = inscripcion(a.consultorio(), paciente(a.consultorio(), dniNuevo()), null, "2026-12-01", "2026-12-01", "ASIGNADA", AHORA);
        UUID cancelada = inscripcion(a.consultorio(), paciente(a.consultorio(), dniNuevo()), null, "2026-12-01", "2026-12-01", "CANCELADA", AHORA);

        // 02:00Z del 2 es todavía el 1 en Buenos Aires: no vence
        reloj.fijar(Instant.parse("2026-12-02T02:00:00Z"));
        vencer.ejecutar();
        assertThat(estadoInscripcion(activa)).isEqualTo("ACTIVA");

        // desde las 03:00Z ya es el 2 allá
        reloj.fijar(Instant.parse("2026-12-02T03:00:00Z"));
        vencer.ejecutar();
        assertThat(estadoInscripcion(activa)).isEqualTo("VENCIDA");
        assertThat(estadoInscripcion(vigente)).isEqualTo("ACTIVA");
        assertThat(estadoInscripcion(asignada)).isEqualTo("ASIGNADA");
        assertThat(estadoInscripcion(cancelada)).isEqualTo("CANCELADA");
    }

    @Test
    void cadaConsultorioVenceSegunSuPropiaZona() {
        jdbc.update("update consultorio set zona_horaria = 'UTC' where id = ?", b.consultorio());
        UUID deA = inscripcion(a.consultorio(), paciente(a.consultorio(), dniNuevo()), "2026-12-01", "2026-12-01");
        UUID deB = inscripcion(b.consultorio(), paciente(b.consultorio(), dniNuevo()), "2026-12-01", "2026-12-01");

        reloj.fijar(Instant.parse("2026-12-02T02:00:00Z"));
        vencer.ejecutar();

        assertThat(estadoInscripcion(deA)).isEqualTo("ACTIVA");
        assertThat(estadoInscripcion(deB)).isEqualTo("VENCIDA");
    }
}
