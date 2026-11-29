package ar.turnos.listaespera;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import ar.turnos.auditoria.AuditService;
import ar.turnos.auth.TokenCuentaService;
import ar.turnos.consultorio.Consultorio;
import ar.turnos.consultorio.Prestacion;
import ar.turnos.consultorio.PrestacionRepository;
import ar.turnos.notificaciones.NotificacionService;
import ar.turnos.notificaciones.TipoNotificacion;
import ar.turnos.pacientes.Dni;
import ar.turnos.pacientes.DniDuplicadoException;
import ar.turnos.pacientes.Paciente;
import ar.turnos.shared.persistence.Restricciones;
import ar.turnos.shared.tenancy.TenantContext;
import ar.turnos.turnos.PrestacionNoEncontradaException;
import ar.turnos.turnos.publico.ReservaPublicaService;

/** Inscripción y baja de la lista de espera (C-17 D3, D4). Corre dentro del {@code TenantContext} del consultorio. */
@Service
class ListaEsperaService {

    private static final String ACTIVA_UNICA = "inscripcion_espera_activa_idx";
    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("d 'de' MMMM", Locale.forLanguageTag("es-AR"));

    private final InscripcionEsperaRepository inscripciones;
    private final OfertaEnvioRepository envios;
    private final PrestacionRepository prestaciones;
    private final ReservaPublicaService reservas;
    private final AuditService auditoria;
    private final NotificacionService notificaciones;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final String baseUrl;

    ListaEsperaService(InscripcionEsperaRepository inscripciones, OfertaEnvioRepository envios, PrestacionRepository prestaciones,
            ReservaPublicaService reservas, AuditService auditoria, NotificacionService notificaciones, TransactionTemplate tx,
            Clock clock, @Value("${app.base-url}") String baseUrl) {
        this.inscripciones = inscripciones;
        this.envios = envios;
        this.prestaciones = prestaciones;
        this.reservas = reservas;
        this.auditoria = auditoria;
        this.notificaciones = notificaciones;
        this.tx = tx;
        this.clock = clock;
        this.baseUrl = baseUrl;
    }

    @Transactional
    public InscripcionResponse inscribir(Consultorio c, InscripcionRequest req) {
        String dni = Dni.normalizar(req.dni());
        LocalDate hoy = ReglasListaEspera.hoy(clock.instant(), ZoneId.of(c.getZonaHoraria()));
        String campo = ReglasListaEspera.campoInvalido(req.fechaDesde(), req.fechaHasta(), hoy, c.getHorizonteReservaDias());
        if (campo != null) {
            throw new RangoInvalidoException(campo, "El rango de fechas no es válido para este consultorio.");
        }
        Prestacion prestacion = req.prestacionId() == null ? null
                : prestaciones.findByIdAndActivaTrueAndReservableOnlineTrue(req.prestacionId())
                        .orElseThrow(PrestacionNoEncontradaException::new);
        Paciente paciente;
        try {
            paciente = reservas.resolverPaciente(c, dni, req.nombre(), req.apellido(), req.email(), req.telefono());
        } catch (DniDuplicadoException e) {
            // Otra inscripción simultánea del mismo DNI creó al paciente primero: es la carrera de RN-LE-01, la misma respuesta.
            // shortcut: si quien lo creó fue una reserva online (no una inscripción), el 409 es engañoso; reintentar lo resuelve.
            throw new InscripcionActivaException();
        }
        if (inscripciones.existsByPacienteIdAndEstado(paciente.getId(), EstadoInscripcion.ACTIVA)) {
            throw new InscripcionActivaException();
        }
        String token = TokensListaEspera.nuevo();
        InscripcionEspera i = new InscripcionEspera(paciente.getId(), prestacion == null ? null : prestacion.getId(),
                req.fechaDesde(), req.fechaHasta(), TokenCuentaService.hash(token));
        try {
            inscripciones.saveAndFlush(i);
        } catch (DataIntegrityViolationException e) {
            // La carrera de dos inscripciones simultáneas la cierra el índice único parcial (RN-LE-01).
            if (Restricciones.viola(e, Restricciones.UNICA, ACTIVA_UNICA)) {
                throw new InscripcionActivaException();
            }
            throw e;
        }
        auditoria.registrar("INSCRIPCION_ESPERA_CREADA", "inscripcion_espera", i.getId(),
                Map.of("fechaDesde", i.getFechaDesde(), "fechaHasta", i.getFechaHasta()));
        Map<String, Object> payload = new HashMap<>();
        payload.put("nombre", paciente.getNombre());
        payload.put("fechaDesde", DIA.format(i.getFechaDesde()));
        payload.put("fechaHasta", DIA.format(i.getFechaHasta()));
        if (prestacion != null) {
            payload.put("prestacion", prestacion.getNombre());
        }
        payload.put("linkBaja", linkBaja(token));
        notificaciones.encolar(TipoNotificacion.INSCRIPCION_ESPERA, paciente.getEmail(), payload, null);
        return new InscripcionResponse(i.getId(), i.getFechaDesde(), i.getFechaHasta(), i.getPrestacionId());
    }

    String linkBaja(String token) {
        return baseUrl + "/lista-espera/baja/" + token;
    }

    /**
     * Baja con el token de la inscripción o el de un envío de oferta (D4). El consultorio se descubre por el hash, en modo
     * sistema solo para esa búsqueda; después todo corre en el contexto del consultorio hallado.
     */
    public void bajaPorToken(String token) {
        String hash = TokenCuentaService.hash(token);
        InscripcionEspera hallada = TenantContext.comoSistema(() -> inscripciones.findByTokenBajaHash(hash)
                .or(() -> envios.findByTokenHash(hash).flatMap(e -> inscripciones.findById(e.getInscripcionId()))))
                .orElseThrow(NoEncontradoListaEsperaException::new);
        UUID id = hallada.getId();
        TenantContext.ejecutarCon(hallada.getConsultorioId(), () -> tx.executeWithoutResult(s -> cancelar(id, false)));
    }

    /** Baja desde el panel: una inscripción asignada o vencida responde 409. */
    @Transactional
    public void bajaDelPanel(UUID id) {
        cancelar(id, true);
    }

    private void cancelar(UUID id, boolean estricto) {
        InscripcionEspera i = inscripciones.findById(id).orElseThrow(NoEncontradoListaEsperaException::new);
        switch (i.getEstado()) {
            case ACTIVA -> {
                i.cancelar();
                auditoria.registrar("INSCRIPCION_ESPERA_CANCELADA", "inscripcion_espera", i.getId(), null);
            }
            case CANCELADA -> {
            }
            default -> {
                if (estricto) {
                    throw new InscripcionNoCancelableException();
                }
            }
        }
    }
}
