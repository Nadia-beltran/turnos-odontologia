package ar.turnos.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import ar.turnos.shared.MailpitClient;
import ar.turnos.shared.tenancy.AbstractTenantIsolationTest;
import ar.turnos.shared.tenancy.TenantContext;
import ar.turnos.shared.tenancy.TenantContextAusenteException;

/** Spec email-notifications: encolado transaccional, datos válidos y aislamiento por consultorio. */
class NotificacionServiceIntegrationTest extends AbstractTenantIsolationTest {

    @Autowired
    NotificacionService service;
    @Autowired
    NotificacionRepository repo;
    @Autowired
    MailpitClient mailpit;

    private Map<String, Object> payload() {
        return Map.of("nombre", "Ana");
    }

    private String destinatario() {
        return "paciente-" + UUID.randomUUID() + "@example.test";
    }

    private int contar(String destinatario) {
        return jdbc.queryForObject("select count(*) from notificacion where destinatario = ?", Integer.class, destinatario);
    }

    private Instant programadaPara(String destinatario) {
        return jdbc.queryForObject("select programada_para from notificacion where destinatario = ?",
                Timestamp.class, destinatario).toInstant();
    }

    // --- Encolado transaccional

    @Test
    void eventoConfirmadoDejaUnaNotificacionPendienteSinEnviarNada() {
        String dest = destinatario();
        mailpit.vaciar();
        comoConsultorio(consultorioA(), () -> service.encolar(TipoNotificacion.RESERVA_CONFIRMADA, dest, payload(), null));

        Map<String, Object> fila = jdbc.queryForMap(
                "select consultorio_id, estado, intentos, prioridad, tipo from notificacion where destinatario = ?", dest);
        assertThat(fila).containsEntry("consultorio_id", consultorioA()).containsEntry("estado", "PENDIENTE")
                .containsEntry("tipo", "RESERVA_CONFIRMADA");
        assertThat(((Number) fila.get("intentos")).intValue()).isZero();
        assertThat(((Number) fila.get("prioridad")).intValue()).isEqualTo(2);
        assertThat(mailpit.mensajes()).isEmpty();
    }

    @Test
    void laPrioridadSeCopiaDelTipo() {
        String dest = destinatario();
        comoConsultorio(consultorioA(), () -> service.encolar(TipoNotificacion.RECORDATORIO, dest, payload(), null));
        assertThat(jdbc.queryForObject("select prioridad from notificacion where destinatario = ?", Integer.class, dest)).isEqualTo(3);
    }

    @Test
    void eventoRevertidoNoDejaNotificacion() {
        String dest = destinatario();
        assertThatThrownBy(() -> comoConsultorio(consultorioA(), () -> {
            service.encolar(TipoNotificacion.RESERVA_CONFIRMADA, dest, payload(), null);
            throw new IllegalStateException("falla el evento");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(contar(dest)).isZero();
    }

    @Test
    void sinFechaProgramadaQuedaParaElMomentoDelEncolado() {
        String dest = destinatario();
        Instant antes = Instant.now().minusSeconds(1);
        comoConsultorio(consultorioA(), () -> service.encolar(TipoNotificacion.RESERVA_CONFIRMADA, dest, payload(), null));
        assertThat(programadaPara(dest)).isBetween(antes, Instant.now().plusSeconds(1));
    }

    @Test
    void conFechaProgramadaLaRespeta() {
        String dest = destinatario();
        Instant futura = Instant.now().plus(1, ChronoUnit.DAYS).truncatedTo(ChronoUnit.MILLIS);
        comoConsultorio(consultorioA(), () -> service.encolar(TipoNotificacion.RECORDATORIO, dest, payload(), futura));
        assertThat(programadaPara(dest)).isEqualTo(futura);
    }

    // --- Datos válidos

    @Test
    void destinatarioInvalidoSeRechazaSinGuardarNada() {
        for (String malo : List.of("no-es-un-email", "a@b", " ", "x".repeat(250) + "@example.test")) {
            assertThatThrownBy(() -> comoConsultorio(consultorioA(),
                    () -> service.encolar(TipoNotificacion.RESERVA_CONFIRMADA, malo, payload(), null)))
                    .isInstanceOf(IllegalArgumentException.class);
        }
        assertThat(contar("no-es-un-email")).isZero();
    }

    @Test
    void faltanTipoOContenidoSeRechaza() {
        assertThatThrownBy(() -> comoConsultorio(consultorioA(), () -> service.encolar(null, destinatario(), payload(), null)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> comoConsultorio(consultorioA(),
                () -> service.encolar(TipoNotificacion.RESERVA_CONFIRMADA, destinatario(), null, null)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void tipoSinPlantillasSeRechazaNombrandoElTipo() {
        String dest = destinatario();
        assertThatThrownBy(() -> comoConsultorio(consultorioA(),
                () -> service.encolar(TipoNotificacion.OFERTA_TOMADA, dest, payload(), null)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("OFERTA_TOMADA");
        assertThat(contar(dest)).isZero();
    }

    // --- Aislamiento

    @Test
    void listadoPropio() {
        String da = destinatario();
        String db = destinatario();
        comoConsultorio(consultorioA(), () -> service.encolar(TipoNotificacion.RESERVA_CONFIRMADA, da, payload(), null));
        comoConsultorio(consultorioB(), () -> service.encolar(TipoNotificacion.RESERVA_CONFIRMADA, db, payload(), null));

        List<Notificacion> vistasPorA = comoConsultorio(consultorioA(), repo::findAll);
        assertThat(vistasPorA).extracting(Notificacion::getDestinatario).contains(da).doesNotContain(db);
        assertThat(vistasPorA).allMatch(n -> consultorioA().equals(n.getConsultorioId()));
    }

    @Test
    void buscarPorIdAjenoDevuelveVacio() {
        String db = destinatario();
        comoConsultorio(consultorioB(), () -> service.encolar(TipoNotificacion.RESERVA_CONFIRMADA, db, payload(), null));
        UUID idB = jdbc.queryForObject("select id from notificacion where destinatario = ?", UUID.class, db);
        assertThat(comoConsultorio(consultorioA(), () -> repo.findById(idB))).isEmpty();
        assertThat(comoConsultorio(consultorioB(), () -> repo.findById(idB))).isPresent();
    }

    @Test
    void encolarSinContextoSeRechazaYNoGuardaNada() {
        String dest = destinatario();
        assertThatThrownBy(() -> tx.execute(status ->
                service.encolar(TipoNotificacion.RESERVA_CONFIRMADA, dest, payload(), null)))
                .isInstanceOf(TenantContextAusenteException.class);
        assertThat(contar(dest)).isZero();
    }

    @Test
    void enModoSistemaQuedaSinConsultorioYNingunConsultorioLaVe() {
        String dest = destinatario();
        TenantContext.comoSistema(() -> tx.execute(status ->
                service.encolar(TipoNotificacion.RECORDATORIO, dest, payload(), null)));
        assertThat(jdbc.queryForObject("select consultorio_id from notificacion where destinatario = ?", UUID.class, dest)).isNull();
        List<Notificacion> vistas = comoConsultorio(consultorioA(), repo::findAll);
        assertThat(vistas).extracting(Notificacion::getDestinatario).doesNotContain(dest);
    }

    // --- Vínculo con el turno y descarte (C-15 D7, D8)

    private UUID turnoDe(UUID consultorio) {
        // Un consultorio tiene un solo sillón (UNIQUE): se crea la primera vez y se reutiliza.
        UUID sillon = UUID.randomUUID();
        jdbc.update("insert into sillon (id, consultorio_id) values (?, ?) on conflict do nothing", sillon, consultorio);
        sillon = jdbc.queryForObject("select id from sillon where consultorio_id = ?", UUID.class, consultorio);
        UUID prestacion = UUID.randomUUID();
        jdbc.update("insert into prestacion (id, consultorio_id, nombre, duracion_min) values (?, ?, ?, 30)",
                prestacion, consultorio, "Consulta " + prestacion);
        UUID paciente = UUID.randomUUID();
        jdbc.update("insert into paciente (id, consultorio_id, dni, nombre, apellido, email, telefono) values (?, ?, ?, 'Paciente', 'Ficticio', 'paciente@example.com', '+54 11 0000-0001')",
                paciente, consultorio, String.valueOf(10_000_000 + (int) (Math.random() * 80_000_000)));
        UUID turno = UUID.randomUUID();
        // Fecha lejana y aleatoria: evita la exclusión por solapamiento entre turnos de distintos tests.
        String inicio = "2040-01-01T00:00:00Z";
        inicio = java.time.Instant.parse(inicio).plus(java.time.Duration.ofMinutes(30L * (long) (Math.random() * 100_000))).toString();
        jdbc.update("insert into turno (id, consultorio_id, sillon_id, paciente_id, prestacion_id, inicio, fin, estado, origen) "
                + "values (?, ?, ?, ?, ?, ?::timestamptz, ?::timestamptz + interval '30 minutes', 'RESERVADO', 'CONSULTORIO')",
                turno, consultorio, sillon, paciente, prestacion, inicio, inicio);
        return turno;
    }

    private String estadoDe(String destinatario) {
        return jdbc.queryForObject("select estado from notificacion where destinatario = ?", String.class, destinatario);
    }

    @Test
    void encolarDeTurnoGuardaElVinculo() {
        UUID turno = turnoDe(consultorioA());
        String dest = destinatario();
        comoConsultorio(consultorioA(),
                () -> service.encolarDeTurno(TipoNotificacion.RECORDATORIO, dest, payload(), null, turno));
        assertThat(jdbc.queryForObject("select turno_id from notificacion where destinatario = ?", UUID.class, dest))
                .isEqualTo(turno);
    }

    @Test
    void encolarDeTurnoDeOtroConsultorioSeRechazaYNoGuardaNada() {
        UUID turnoDeB = turnoDe(consultorioB());
        String dest = destinatario();
        assertThatThrownBy(() -> comoConsultorio(consultorioA(),
                () -> service.encolarDeTurno(TipoNotificacion.RECORDATORIO, dest, payload(), null, turnoDeB)))
                .isInstanceOf(RuntimeException.class);
        assertThat(contar(dest)).isZero();
    }

    @Test
    void descartaSoloLasPendientesDelTurnoYDelTipo() {
        UUID turno = turnoDe(consultorioA());
        UUID otroTurno = turnoDe(consultorioA());
        String recordatorio = destinatario();
        String delOtroTurno = destinatario();
        String otroTipo = destinatario();
        comoConsultorio(consultorioA(), () -> {
            service.encolarDeTurno(TipoNotificacion.RECORDATORIO, recordatorio, payload(), null, turno);
            service.encolarDeTurno(TipoNotificacion.RECORDATORIO, delOtroTurno, payload(), null, otroTurno);
            service.encolarDeTurno(TipoNotificacion.TURNO_CANCELADO, otroTipo, payload(), null, turno);
            return null;
        });

        int descartadas = comoConsultorio(consultorioA(),
                () -> service.descartarPendientes(turno, TipoNotificacion.RECORDATORIO));

        assertThat(descartadas).isEqualTo(1);
        assertThat(estadoDe(recordatorio)).isEqualTo("DESCARTADA");
        assertThat(estadoDe(delOtroTurno)).isEqualTo("PENDIENTE");
        assertThat(estadoDe(otroTipo)).isEqualTo("PENDIENTE");
    }

    @Test
    void unaEnviadaSigueEnviada() {
        UUID turno = turnoDe(consultorioA());
        String dest = destinatario();
        comoConsultorio(consultorioA(),
                () -> service.encolarDeTurno(TipoNotificacion.RECORDATORIO, dest, payload(), null, turno));
        jdbc.update("update notificacion set estado = 'ENVIADA', enviada_at = now() where destinatario = ?", dest);

        int descartadas = comoConsultorio(consultorioA(),
                () -> service.descartarPendientes(turno, TipoNotificacion.RECORDATORIO));

        assertThat(descartadas).isZero();
        assertThat(estadoDe(dest)).isEqualTo("ENVIADA");
    }

    @Test
    void noTocaLasNotificacionesDeOtroConsultorio() {
        UUID turnoDeA = turnoDe(consultorioA());
        String dest = destinatario();
        comoConsultorio(consultorioA(),
                () -> service.encolarDeTurno(TipoNotificacion.RECORDATORIO, dest, payload(), null, turnoDeA));

        int descartadas = comoConsultorio(consultorioB(),
                () -> service.descartarPendientes(turnoDeA, TipoNotificacion.RECORDATORIO));

        assertThat(descartadas).isZero();
        assertThat(estadoDe(dest)).isEqualTo("PENDIENTE");
    }

    @Test
    void elConsultorioNoSeAceptaDeAfuera() {
        // encolar no tiene parámetro de consultorio (RN-MT-02): siempre toma el del contexto.
        assertThat(NotificacionService.class.getDeclaredMethods())
                .filteredOn(m -> m.getName().equals("encolar"))
                .isNotEmpty()
                .allSatisfy(m -> assertThat(List.of((Object[]) m.getParameterTypes())).doesNotContain(UUID.class));
    }
}
