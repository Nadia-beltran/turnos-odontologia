package ar.turnos.listaespera;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

import ar.turnos.auditoria.AuditService;
import ar.turnos.auth.TokenCuentaService;
import ar.turnos.consultorio.Consultorio;
import ar.turnos.consultorio.ConsultorioRepository;
import ar.turnos.consultorio.Prestacion;
import ar.turnos.consultorio.PrestacionRepository;
import ar.turnos.notificaciones.NotificacionService;
import ar.turnos.notificaciones.TipoNotificacion;
import ar.turnos.pacientes.Paciente;
import ar.turnos.pacientes.PacienteService;
import ar.turnos.shared.persistence.Restricciones;
import ar.turnos.shared.tenancy.TenantContext;
import ar.turnos.turnos.TurnoLiberado;

/**
 * Crea la oferta cuando un turno se libera (C-17 D5, RN-LE-02). Corre después del commit de la cancelación o reprogramación,
 * en una transacción propia: si falla, el horario queda liberado y vuelve solo a la reserva online (no revierte nada).
 */
@Component
class OfertaListener {

    /** SU-14: tope de destinatarios por oferta. */
    static final int MAX_DESTINATARIOS = 20;

    private static final Logger log = LoggerFactory.getLogger(OfertaListener.class);
    private static final String OFERTA_UNICA = "oferta_hueco_turno_liberado_id_key";
    private static final Locale ES_AR = Locale.forLanguageTag("es-AR");
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", ES_AR);
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm", ES_AR);

    private final OfertaHuecoRepository ofertas;
    private final OfertaEnvioRepository envios;
    private final InscripcionEsperaRepository inscripciones;
    private final ConsultorioRepository consultorios;
    private final PrestacionRepository prestaciones;
    private final PacienteService pacientes;
    private final NotificacionService notificaciones;
    private final AuditService auditoria;
    private final Clock clock;
    private final String baseUrl;
    private final TransactionTemplate nuevaTx;

    OfertaListener(OfertaHuecoRepository ofertas, OfertaEnvioRepository envios, InscripcionEsperaRepository inscripciones,
            ConsultorioRepository consultorios, PrestacionRepository prestaciones, PacienteService pacientes,
            NotificacionService notificaciones, AuditService auditoria, Clock clock, PlatformTransactionManager txManager,
            @Value("${app.base-url}") String baseUrl) {
        this.ofertas = ofertas;
        this.envios = envios;
        this.inscripciones = inscripciones;
        this.consultorios = consultorios;
        this.prestaciones = prestaciones;
        this.pacientes = pacientes;
        this.notificaciones = notificaciones;
        this.auditoria = auditoria;
        this.clock = clock;
        this.baseUrl = baseUrl;
        this.nuevaTx = new TransactionTemplate(txManager);
        // En AFTER_COMMIT la transacción de la liberación sigue "activa" para Spring: hace falta una nueva.
        this.nuevaTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void alLiberarse(TurnoLiberado e) {
        try {
            TenantContext.ejecutarCon(e.consultorioId(), () -> nuevaTx.executeWithoutResult(status -> crearOferta(e, status)));
        } catch (RuntimeException ex) {
            // Solo ids y la clase del error: el mensaje puede traer datos personales (RN-SG-06).
            log.error("No se pudo crear la oferta del turno liberado turnoId={} consultorioId={}: {}", e.turnoId(), e.consultorioId(),
                    ex.getClass().getSimpleName());
        }
    }

    private void crearOferta(TurnoLiberado e, org.springframework.transaction.TransactionStatus status) {
        Consultorio c = consultorios.findById(e.consultorioId()).orElseThrow();
        Instant ahora = clock.instant();
        Duration anticipacion = Duration.ofMinutes(c.getAnticipacionMinimaReservaMin());
        if (e.esSobreturno() || !e.inicio().isAfter(ahora.plus(anticipacion))) {
            return;
        }
        if (ofertas.existsByTurnoLiberadoId(e.turnoId())) {
            return;
        }
        OfertaHueco oferta = new OfertaHueco(e.sillonId(), e.turnoId(), e.prestacionId(), e.inicio(), e.fin(),
                e.inicio().minus(anticipacion));
        try {
            ofertas.saveAndFlush(oferta);
        } catch (DataIntegrityViolationException ex) {
            // Otro proceso la creó entre la consulta y el insert: la UNIQUE de turno_liberado_id es la garantía.
            if (Restricciones.viola(ex, Restricciones.UNICA, OFERTA_UNICA)) {
                log.info("La oferta del turno turnoId={} ya existía", e.turnoId());
                status.setRollbackOnly();
                return;
            }
            throw ex;
        }
        auditoria.registrar("OFERTA_CREADA", "oferta_hueco", oferta.getId(), Map.of("turnoLiberadoId", e.turnoId()));

        ZoneId zona = ZoneId.of(c.getZonaHoraria());
        int minutos = (int) Duration.between(e.inicio(), e.fin()).toMinutes();
        List<InscripcionEspera> compatibles = inscripciones.compatibles(e.inicio().atZone(zona).toLocalDate(), e.pacienteId(),
                minutos, PageRequest.of(0, MAX_DESTINATARIOS));
        if (compatibles.isEmpty()) {
            oferta.expirar();
            return;
        }
        for (InscripcionEspera i : compatibles) {
            enviar(c, zona, oferta, i, ahora);
        }
    }

    private void enviar(Consultorio c, ZoneId zona, OfertaHueco oferta, InscripcionEspera i, Instant ahora) {
        String token = TokensListaEspera.nuevo();
        OfertaEnvio envio = envios.saveAndFlush(new OfertaEnvio(oferta.getId(), i.getId(), TokenCuentaService.hash(token), ahora));
        Paciente p = pacientes.obtener(i.getPacienteId());
        Prestacion prestacion = prestaciones.findById(i.getPrestacionId() != null ? i.getPrestacionId() : oferta.getPrestacionId())
                .orElseThrow();
        ZonedDateTime inicio = oferta.getInicio().atZone(zona);
        Map<String, Object> payload = new HashMap<>();
        payload.put("nombre", p.getNombre());
        payload.put("prestacion", prestacion.getNombre());
        payload.put("fecha", FECHA.format(inicio));
        payload.put("hora", HORA.format(inicio));
        payload.put("link", baseUrl + "/o/" + token);
        payload.put("linkBaja", baseUrl + "/lista-espera/baja/" + token);
        if (c.getDireccion() != null) {
            payload.put("direccion", c.getDireccion());
        }
        notificaciones.encolarDeOferta(TipoNotificacion.OFERTA_HUECO, p.getEmail(), payload, null, envio.getId());
    }
}
