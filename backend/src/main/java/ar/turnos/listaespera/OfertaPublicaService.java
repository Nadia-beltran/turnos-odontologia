package ar.turnos.listaespera;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Map;
import java.util.UUID;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import ar.turnos.auditoria.AuditService;
import ar.turnos.auth.TokenCuentaService;
import ar.turnos.consultorio.Consultorio;
import ar.turnos.consultorio.ConsultorioRepository;
import ar.turnos.consultorio.Prestacion;
import ar.turnos.consultorio.PrestacionRepository;
import ar.turnos.shared.tenancy.TenantContext;
import ar.turnos.turnos.HorarioOcupadoException;
import ar.turnos.turnos.OrigenTurno;
import ar.turnos.turnos.Turno;
import ar.turnos.turnos.TurnoService;

/** Consulta y aceptación de una oferta por su token (C-17 D6, D7). El consultorio se descubre por el hash del token. */
@Service
class OfertaPublicaService {

    /** Datos públicos del consultorio (RN-SG-06: sin datos de otros destinatarios ni DNI). */
    record ConsultorioOferta(String nombre, String direccion, String telefono, String emailContacto) {
    }

    record OfertaResponse(EstadoOferta estado, OffsetDateTime inicio, OffsetDateTime fin, String prestacion,
            ConsultorioOferta consultorio) {
    }

    record AceptacionResponse(UUID turnoId, OffsetDateTime inicio, OffsetDateTime fin, String prestacion) {
    }

    private final OfertaEnvioRepository envios;
    private final OfertaHuecoRepository ofertas;
    private final InscripcionEsperaRepository inscripciones;
    private final ConsultorioRepository consultorios;
    private final PrestacionRepository prestaciones;
    private final TurnoService turnoService;
    private final AuditService auditoria;
    private final TransactionTemplate tx;
    private final Clock clock;

    OfertaPublicaService(OfertaEnvioRepository envios, OfertaHuecoRepository ofertas, InscripcionEsperaRepository inscripciones,
            ConsultorioRepository consultorios, PrestacionRepository prestaciones, TurnoService turnoService,
            AuditService auditoria, TransactionTemplate tx, Clock clock) {
        this.envios = envios;
        this.ofertas = ofertas;
        this.inscripciones = inscripciones;
        this.consultorios = consultorios;
        this.prestaciones = prestaciones;
        this.turnoService = turnoService;
        this.auditoria = auditoria;
        this.tx = tx;
        this.clock = clock;
    }

    /** Estado guardado: hasta el próximo tick una oferta vencida puede verse {@code ABIERTA} (P14); aceptar responde 410. */
    OfertaResponse consultar(String token) {
        OfertaEnvio ref = buscar(token);
        return TenantContext.ejecutarCon(ref.getConsultorioId(), () -> tx.execute(s -> {
            OfertaHueco oferta = ofertas.findById(ref.getOfertaId()).orElseThrow(NoEncontradoListaEsperaException::new);
            InscripcionEspera inscripcion = inscripciones.findById(ref.getInscripcionId()).orElseThrow(NoEncontradoListaEsperaException::new);
            Consultorio c = consultorios.findById(ref.getConsultorioId()).orElseThrow();
            ZoneId zona = ZoneId.of(c.getZonaHoraria());
            Prestacion p = prestacionAsignada(inscripcion, oferta);
            Instant fin = oferta.getInicio().plus(Duration.ofMinutes(p.getDuracionMin()));
            return new OfertaResponse(oferta.getEstado(), oferta.getInicio().atZone(zona).toOffsetDateTime(),
                    fin.atZone(zona).toOffsetDateTime(), p.getNombre(),
                    new ConsultorioOferta(c.getNombre(), c.getDireccion(), c.getTelefono(), c.getEmailContacto()));
        }));
    }

    AceptacionResponse aceptar(String token) {
        OfertaEnvio ref = buscar(token);
        UUID consultorioId = ref.getConsultorioId();
        try {
            return TenantContext.ejecutarCon(consultorioId, () -> tx.execute(s -> aceptarEnTransaccion(ref.getId())));
        } catch (HorarioOcupadoException e) {
            // La transacción de la aceptación ya se revirtió: la anulación va en una nueva y solo si nadie la tomó (SU-05).
            TenantContext.ejecutarCon(consultorioId, () -> tx.executeWithoutResult(s -> anularSiSigueAbierta(ref.getOfertaId())));
            throw new OfertaTomadaException();
        } catch (OptimisticLockingFailureException e) {
            throw new OfertaTomadaException();
        }
    }

    private AceptacionResponse aceptarEnTransaccion(UUID envioId) {
        OfertaEnvio envio = envios.findById(envioId).orElseThrow(NoEncontradoListaEsperaException::new);
        OfertaHueco oferta = ofertas.findById(envio.getOfertaId()).orElseThrow(NoEncontradoListaEsperaException::new);
        InscripcionEspera inscripcion = inscripciones.findById(envio.getInscripcionId()).orElseThrow(NoEncontradoListaEsperaException::new);
        Instant ahora = clock.instant();
        if (oferta.getEstado() == EstadoOferta.TOMADA || oferta.getEstado() == EstadoOferta.ANULADA) {
            throw new OfertaTomadaException();
        }
        if (oferta.getEstado() == EstadoOferta.EXPIRADA || !oferta.getExpiraAt().isAfter(ahora)
                || inscripcion.getEstado() != EstadoInscripcion.ACTIVA) {
            throw new OfertaExpiradaException();
        }
        Prestacion prestacion = prestacionAsignada(inscripcion, oferta);
        // Único camino que crea turnos: hereda el lock del sillón y la exclusión de C-10 (D6).
        Turno turno = turnoService.crear(inscripcion.getPacienteId(), prestacion.getId(), oferta.getInicio(), OrigenTurno.LISTA_ESPERA, false);
        turnoService.confirmar(turno.getId());
        oferta.tomar(turno.getId());
        envio.aceptar(ahora);
        inscripcion.asignar();
        ofertas.saveAndFlush(oferta);
        auditoria.registrar("OFERTA_TOMADA", "oferta_hueco", oferta.getId(), Map.of("turnoId", turno.getId()));
        ZoneId zona = ZoneId.of(consultorios.findById(oferta.getConsultorioId()).orElseThrow().getZonaHoraria());
        return new AceptacionResponse(turno.getId(), turno.getInicio().atZone(zona).toOffsetDateTime(),
                turno.getFin().atZone(zona).toOffsetDateTime(), prestacion.getNombre());
    }

    private void anularSiSigueAbierta(UUID ofertaId) {
        OfertaHueco oferta = ofertas.findById(ofertaId).orElseThrow(NoEncontradoListaEsperaException::new);
        if (oferta.getEstado() == EstadoOferta.ABIERTA) {
            oferta.anular();
            ofertas.saveAndFlush(oferta);
            auditoria.registrar("OFERTA_ANULADA", "oferta_hueco", oferta.getId(), null);
        }
    }

    /** RN-LE-06: la prestación de la inscripción si eligió una; si no, la del turno liberado. */
    private Prestacion prestacionAsignada(InscripcionEspera inscripcion, OfertaHueco oferta) {
        UUID id = inscripcion.getPrestacionId() != null ? inscripcion.getPrestacionId() : oferta.getPrestacionId();
        return prestaciones.findById(id).orElseThrow();
    }

    /** Resuelve el envío por el hash del token, sin consultorio en el contexto porque todavía no se conoce (RN-MT-02). */
    private OfertaEnvio buscar(String token) {
        return TenantContext.comoSistema(() -> envios.findByTokenHash(TokenCuentaService.hash(token)))
                .orElseThrow(NoEncontradoListaEsperaException::new);
    }
}
