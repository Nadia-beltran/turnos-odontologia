package ar.turnos.turnos;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ar.turnos.auditoria.AuditService;
import ar.turnos.consultorio.Prestacion;
import ar.turnos.consultorio.PrestacionRepository;
import ar.turnos.consultorio.Sillon;
import ar.turnos.pacientes.PacienteService;
import ar.turnos.shared.persistence.Restricciones;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;

/**
 * Único punto que crea y cambia turnos: audita y avisa siempre (design D6). Los métodos de escritura son
 * transaccionales y se unen a la transacción de quien llama.
 *
 * <p>Un {@link HorarioOcupadoException} deja la transacción marcada para rollback y la sesión inutilizable: quien
 * quiera reintentar (por ejemplo, ofrecer un sobreturno) lo hace en una transacción nueva.
 */
@Service
public class TurnoService {

    private static final String EXCLUSION = "turno_sin_solapamiento";

    /** Turno nuevo de una reprogramación y su token de gestión en claro (se entrega una sola vez). */
    public record Reprogramacion(Turno turno, String token) {
    }

    @PersistenceContext
    private EntityManager em;

    private final TurnoRepository turnos;
    private final PacienteService pacientes;
    private final PrestacionRepository prestaciones;
    private final TokenService tokens;
    private final AuditService auditoria;
    private final ApplicationEventPublisher eventos;
    private final Clock clock;

    TurnoService(TurnoRepository turnos, PacienteService pacientes, PrestacionRepository prestaciones,
            TokenService tokens, AuditService auditoria, ApplicationEventPublisher eventos,
            Clock clock) {
        this.turnos = turnos;
        this.pacientes = pacientes;
        this.prestaciones = prestaciones;
        this.tokens = tokens;
        this.auditoria = auditoria;
        this.eventos = eventos;
        this.clock = clock;
    }

    /**
     * Crea un turno {@code RESERVADO} en el sillón del consultorio, con el fin según la duración actual de la prestación.
     *
     * @throws HorarioOcupadoException si la base rechaza el solapamiento (RN-AG-01)
     */
    @Transactional
    public Turno crear(UUID pacienteId, UUID prestacionId, Instant inicio, OrigenTurno origen, boolean esSobreturno) {
        pacientes.obtener(pacienteId);
        Prestacion prestacion = prestaciones.findById(prestacionId).orElseThrow(PrestacionNoEncontradaException::new);
        Turno t = insertar(pacienteId, prestacion, inicio, origen, esSobreturno, null);
        auditoria.registrar("TURNO_CREADO", "turno", t.getId(), Map.of("origen", origen, "esSobreturno", esSobreturno));
        return t;
    }

    /** Turnos activos (sobreturnos incluidos) que se superponen con [desde, hasta), por inicio. Para C-11. */
    @Transactional(readOnly = true)
    public List<Turno> turnosActivosEntre(Instant desde, Instant hasta) {
        return turnos.activosEntre(desde, hasta);
    }

    /** Idempotente: confirmar un turno ya confirmado no cambia nada ni audita (RN-EX-01). */
    @Transactional
    public Turno confirmar(UUID turnoId) {
        Turno t = cargar(turnoId);
        TurnoEstado previo = t.getEstado();
        if (t.confirmar()) {
            auditoria.registrar("TURNO_CONFIRMADO", "turno", t.getId(), Map.of("estadoPrevio", previo));
        }
        return t;
    }

    @Transactional
    public Turno cancelar(UUID turnoId, CanceladoPor quien) {
        Turno t = cargar(turnoId);
        TurnoEstado previo = t.getEstado();
        t.cancelar(quien, clock.instant());
        auditoria.registrar("TURNO_CANCELADO", "turno", t.getId(), Map.of("estadoPrevio", previo, "canceladoPor", quien));
        eventos.publishEvent(TurnoLiberado.de(t));
        return t;
    }

    @Transactional
    public Turno registrarAsistencia(UUID turnoId, TurnoEstado destino) {
        Turno t = cargar(turnoId);
        TurnoEstado previo = t.getEstado();
        t.registrarAsistencia(destino, clock.instant());
        auditoria.registrar("TURNO_ASISTENCIA_REGISTRADA", "turno", t.getId(), Map.of("estadoPrevio", previo));
        return t;
    }

    @Transactional
    public Turno corregirAsistencia(UUID turnoId, TurnoEstado destino) {
        Turno t = cargar(turnoId);
        TurnoEstado previo = t.getEstado();
        t.corregirAsistencia(destino);
        auditoria.registrar("TURNO_ASISTENCIA_CORREGIDA", "turno", t.getId(), Map.of("estadoPrevio", previo));
        return t;
    }

    /**
     * Reprogramación atómica (RN-TU-05, RN-TU-07): el original pasa a {@code REPROGRAMADO}, nace un turno nuevo que lo
     * referencia, el token del original se revoca y se emite uno nuevo. Si el horario nuevo está ocupado, todo se revierte.
     */
    @Transactional
    public Reprogramacion reprogramar(UUID turnoId, Instant nuevoInicio) {
        Turno original = cargar(turnoId);
        Prestacion prestacion = prestaciones.findById(original.getPrestacionId())
                .orElseThrow(PrestacionNoEncontradaException::new);
        TurnoEstado previo = original.getEstado();
        original.marcarReprogramado();
        // El original tiene que dejar de ocupar su horario en la base antes del insert (si no, chocaría consigo mismo).
        turnos.flush();
        Turno nuevo = insertar(original.getPacienteId(), prestacion, nuevoInicio, original.getOrigen(), false, original.getId());
        tokens.revocar(original.getId());
        String token = tokens.emitir(nuevo.getId());
        auditoria.registrar("TURNO_REPROGRAMADO", "turno", original.getId(),
                Map.of("estadoPrevio", previo, "turnoNuevoId", nuevo.getId()));
        eventos.publishEvent(TurnoLiberado.de(original));
        return new Reprogramacion(nuevo, token);
    }

    private Turno cargar(UUID id) {
        return turnos.findById(id).orElseThrow(TurnoNoEncontradoException::new);
    }

    private Turno insertar(UUID pacienteId, Prestacion prestacion, Instant inicio, OrigenTurno origen, boolean esSobreturno,
            UUID turnoOrigenId) {
        // Serializa las altas del sillón: sin esto, dos inserts simultáneos del mismo horario pueden terminar en deadlock
        // (40P01) dentro del chequeo de exclusión, en vez del 23P01 que se traduce. La exclusión sigue siendo la garantía.
        Sillon sillon = em.createQuery("select s from Sillon s", Sillon.class).setLockMode(LockModeType.PESSIMISTIC_WRITE)
                .getResultStream().findFirst()
                .orElseThrow(() -> new IllegalStateException("El consultorio no tiene sillón"));
        Instant fin = inicio.plus(Duration.ofMinutes(prestacion.getDuracionMin()));
        try {
            return turnos.saveAndFlush(new Turno(sillon.getId(), pacienteId, prestacion.getId(), inicio, fin, origen,
                    esSobreturno, turnoOrigenId));
        } catch (DataIntegrityViolationException e) {
            if (Restricciones.viola(e, Restricciones.EXCLUSION, EXCLUSION)) {
                throw new HorarioOcupadoException();
            }
            throw e;
        }
    }
}
