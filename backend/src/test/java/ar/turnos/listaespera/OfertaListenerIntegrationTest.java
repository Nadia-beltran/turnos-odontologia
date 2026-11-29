package ar.turnos.listaespera;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;

import ar.turnos.shared.tenancy.TenantContext;
import ar.turnos.turnos.CanceladoPor;
import ar.turnos.turnos.OrigenTurno;
import ar.turnos.turnos.Turno;
import ar.turnos.turnos.TurnoEstado;
import ar.turnos.turnos.TurnoLiberado;
import ar.turnos.turnos.TurnoService;

/** Spec waitlist: "Oferta al liberarse un turno" y "Destinatarios compatibles". Ahora = 2026-12-01 12:00Z; anticipación 60 min. */
class OfertaListenerIntegrationTest extends AbstractListaEsperaTest {

    private static final Instant JUEVES_13 = Instant.parse("2026-12-03T13:00:00Z");

    @Autowired
    TurnoService turnos;

    @Autowired
    ApplicationEventPublisher eventos;

    private Turno crear(Clinica c, Instant inicio, boolean sobreturno) {
        return TenantContext.ejecutarCon(c.consultorio(),
                () -> turnos.crear(c.paciente(), c.consulta(), inicio, OrigenTurno.CONSULTORIO, sobreturno));
    }

    private void cancelar(Clinica c, Turno t) {
        TenantContext.ejecutarCon(c.consultorio(), () -> turnos.cancelar(t.getId(), CanceladoPor.CONSULTORIO));
    }

    private UUID compatible(Clinica c) {
        return inscripcion(c.consultorio(), paciente(c.consultorio(), dniNuevo()), "2026-12-01", "2026-12-10");
    }

    private int ofertas(Clinica c) {
        return contar("select count(*) from oferta_hueco where consultorio_id = ?", c.consultorio());
    }

    private int envios(Clinica c) {
        return contar("select count(*) from oferta_envio where consultorio_id = ?", c.consultorio());
    }

    private int emails(Clinica c) {
        return contar("select count(*) from notificacion where consultorio_id = ? and tipo = 'OFERTA_HUECO'", c.consultorio());
    }

    @Test
    void cancelacionConAnticipacionCreaLaOfertaYEnviaElEmail() {
        UUID inscripcion = compatible(a);
        Turno t = crear(a, JUEVES_13, false);

        cancelar(a, t);

        var oferta = jdbc.queryForMap("select * from oferta_hueco where consultorio_id = ?", a.consultorio());
        assertThat(oferta.get("estado")).isEqualTo("ABIERTA");
        assertThat(((java.sql.Timestamp) oferta.get("inicio")).toInstant()).isEqualTo(JUEVES_13);
        assertThat(((java.sql.Timestamp) oferta.get("fin")).toInstant()).isEqualTo(JUEVES_13.plusSeconds(1800));
        assertThat(((java.sql.Timestamp) oferta.get("expira_at")).toInstant()).isEqualTo(Instant.parse("2026-12-03T12:00:00Z"));
        assertThat(oferta.get("turno_liberado_id")).isEqualTo(t.getId());
        assertThat(auditorias("OFERTA_CREADA", (UUID) oferta.get("id"))).isEqualTo(1);

        UUID envio = jdbc.queryForObject("select id from oferta_envio where inscripcion_id = ?", UUID.class, inscripcion);
        assertThat(jdbc.queryForObject("select oferta_envio_id from notificacion where tipo = 'OFERTA_HUECO' and consultorio_id = ?",
                UUID.class, a.consultorio())).isEqualTo(envio);
        String payload = jdbc.queryForObject("select payload::text from notificacion where tipo = 'OFERTA_HUECO' and consultorio_id = ?",
                String.class, a.consultorio());
        assertThat(payload).contains("\"hora\": \"10:00\"").contains("/o/").contains("/lista-espera/baja/").doesNotContain("dni");
    }

    @Test
    void reprogramacionTambienCreaOferta() {
        compatible(a);
        Turno t = crear(a, JUEVES_13, false);

        TenantContext.ejecutarCon(a.consultorio(), () -> turnos.reprogramar(t.getId(), Instant.parse("2026-12-04T13:00:00Z")));

        assertThat(jdbc.queryForObject("select turno_liberado_id from oferta_hueco where consultorio_id = ?", UUID.class, a.consultorio()))
                .isEqualTo(t.getId());
    }

    @Test
    void liberacionCercanaNoCreaOferta() {
        compatible(a);
        cancelar(a, crear(a, Instant.parse("2026-12-01T12:30:00Z"), false));
        assertThat(ofertas(a)).isZero();
    }

    @Test
    void sobreturnoNoCreaOferta() {
        compatible(a);
        cancelar(a, crear(a, JUEVES_13, true));
        assertThat(ofertas(a)).isZero();
    }

    @Test
    void transaccionRevertidaNoCreaOferta() {
        compatible(a);
        Turno t = crear(a, JUEVES_13, false);
        assertThatThrownBy(() -> TenantContext.ejecutarCon(a.consultorio(), () -> tx.execute(status -> {
            turnos.cancelar(t.getId(), CanceladoPor.CONSULTORIO);
            throw new IllegalStateException("falla después de cancelar");
        }))).isInstanceOf(IllegalStateException.class);

        assertThat(ofertas(a)).isZero();
    }

    @Test
    void avisoRepetidoDejaUnaSolaOfertaYNoReenvia() {
        compatible(a);
        Turno t = crear(a, JUEVES_13, false);
        cancelar(a, t);
        TurnoLiberado aviso = new TurnoLiberado(a.consultorio(), t.getId(), a.sillon(), a.paciente(), a.consulta(), JUEVES_13,
                JUEVES_13.plusSeconds(1800), false, TurnoEstado.CANCELADO);

        TenantContext.ejecutarCon(a.consultorio(), () -> tx.executeWithoutResult(s -> eventos.publishEvent(aviso)));

        assertThat(ofertas(a)).isEqualTo(1);
        assertThat(envios(a)).isEqualTo(1);
        assertThat(emails(a)).isEqualTo(1);
    }

    @Test
    void soloRecibenLasInscripcionesCompatibles() {
        UUID dentro = compatible(a);
        UUID otroDia = inscripcion(a.consultorio(), paciente(a.consultorio(), dniNuevo()), "2026-12-05", "2026-12-10");
        UUID larga = prestacion(a.consultorio(), "Limpieza larga", 60);
        UUID prestacionLarga = inscripcion(a.consultorio(), paciente(a.consultorio(), dniNuevo()), larga, "2026-12-01", "2026-12-10", "ACTIVA", AHORA);
        UUID inactiva = prestacion(a.consultorio(), "Ya no se ofrece", 30);
        jdbc.update("update prestacion set activa = false where id = ?", inactiva);
        UUID prestacionInactiva = inscripcion(a.consultorio(), paciente(a.consultorio(), dniNuevo()), inactiva, "2026-12-01", "2026-12-10", "ACTIVA", AHORA);
        UUID entra = prestacion(a.consultorio(), "Control corto", 15);
        UUID prestacionCorta = inscripcion(a.consultorio(), paciente(a.consultorio(), dniNuevo()), entra, "2026-12-01", "2026-12-10", "ACTIVA", AHORA);
        UUID liberador = inscripcion(a.consultorio(), a.paciente(), "2026-12-01", "2026-12-10");
        UUID cancelada = inscripcion(a.consultorio(), paciente(a.consultorio(), dniNuevo()), null, "2026-12-01", "2026-12-10", "CANCELADA", AHORA);
        UUID deOtroConsultorio = compatible(b);

        cancelar(a, crear(a, JUEVES_13, false));

        List<UUID> recibieron = jdbc.queryForList("select inscripcion_id from oferta_envio where consultorio_id = ?", UUID.class,
                a.consultorio());
        assertThat(recibieron).containsExactlyInAnyOrder(dentro, prestacionCorta);
        assertThat(recibieron).doesNotContain(otroDia, prestacionLarga, prestacionInactiva, liberador, cancelada, deOtroConsultorio);
        assertThat(envios(b)).isZero();
        assertThat(emails(a)).isEqualTo(2);
    }

    @Test
    void topeDe20PorAntiguedad() {
        for (int i = 0; i < 25; i++) {
            inscripcion(a.consultorio(), paciente(a.consultorio(), dniNuevo()), null, "2026-12-01", "2026-12-10", "ACTIVA",
                    AHORA.minusSeconds(3600L * (25 - i)));
        }

        cancelar(a, crear(a, JUEVES_13, false));

        assertThat(envios(a)).isEqualTo(20);
        assertThat(jdbc.queryForObject("select count(*) from oferta_envio e join inscripcion_espera i on i.id = e.inscripcion_id "
                + "where e.consultorio_id = ? and i.created_at < ?", Integer.class, a.consultorio(),
                java.sql.Timestamp.from(AHORA.minusSeconds(3600L * 5)))).isEqualTo(20);
        assertThat(emails(a)).isEqualTo(20);
    }

    @Test
    void sinCompatiblesLaOfertaExpiraYElHorarioSigueVisibleOnline() throws Exception {
        inscripcion(a.consultorio(), paciente(a.consultorio(), dniNuevo()), "2026-12-20", "2026-12-25");
        jdbc.update("insert into horario_atencion (id, consultorio_id, dia_semana, hora_inicio, hora_fin) values (?, ?, 4, '09:00', '18:00')",
                UUID.randomUUID(), a.consultorio());

        cancelar(a, crear(a, JUEVES_13, false));

        assertThat(jdbc.queryForObject("select estado from oferta_hueco where consultorio_id = ?", String.class, a.consultorio()))
                .isEqualTo("EXPIRADA");
        assertThat(emails(a)).isZero();
        mvc.perform(get("/api/public/c/" + slug(a.consultorio()) + "/disponibilidad?prestacion=" + a.consulta()
                + "&desde=2026-12-03&hasta=2026-12-03")).andExpect(status().isOk()).andExpect(content().string(containsString("2026-12-03T10:00")));
    }

    @Test
    void conOfertaAbiertaElHorarioSigueReservableOnline() throws Exception {
        compatible(a);
        jdbc.update("insert into horario_atencion (id, consultorio_id, dia_semana, hora_inicio, hora_fin) values (?, ?, 4, '09:00', '18:00')",
                UUID.randomUUID(), a.consultorio());
        cancelar(a, crear(a, JUEVES_13, false));
        assertThat(jdbc.queryForObject("select estado from oferta_hueco where consultorio_id = ?", String.class, a.consultorio()))
                .isEqualTo("ABIERTA");

        mvc.perform(post("/api/public/c/" + slug(a.consultorio()) + "/reservas").contentType(MediaType.APPLICATION_JSON)
                .content("{\"prestacionId\":\"" + a.consulta() + "\",\"inicio\":\"2026-12-03T10:00:00-03:00\",\"nombre\":\"Paciente\","
                        + "\"apellido\":\"Ficticio\",\"dni\":\"30777001\",\"email\":\"p30777001@example.com\",\"telefono\":\"+54 11 4444-0000\"}"))
                .andExpect(status().isCreated());
    }

    @Test
    void siElListenerFallaLaCancelacionQuedaHecha() {
        UUID paciente = paciente(a.consultorio(), dniNuevo());
        jdbc.update("update paciente set email = 'sin-arroba' where id = ?", paciente);
        inscripcion(a.consultorio(), paciente, "2026-12-01", "2026-12-10");
        Turno t = crear(a, JUEVES_13, false);

        cancelar(a, t);

        assertThat(jdbc.queryForObject("select estado from turno where id = ?", String.class, t.getId())).isEqualTo("CANCELADO");
        assertThat(ofertas(a)).isZero();
        assertThat(envios(a)).isZero();
    }
}
