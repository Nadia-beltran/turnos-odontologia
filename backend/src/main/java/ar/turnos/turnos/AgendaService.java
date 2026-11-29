package ar.turnos.turnos;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import ar.turnos.consultorio.ConsultorioRepository;
import ar.turnos.pacientes.PacienteResponse;
import ar.turnos.pacientes.PacienteService;
import ar.turnos.shared.tenancy.TenantContext;

/**
 * Casos de uso del consultorio sobre su agenda (design D1): hora local a UTC, inicio futuro, RN-TU-04 y registro o
 * corrección de asistencia. Escribe siempre a través de {@link TurnoService}.
 */
@Service
public class AgendaService {

    static final int MAX_DIAS = 31;

    private final TurnoService turnos;
    private final TurnoRepository repo;
    private final ConsultorioRepository consultorios;
    private final Clock clock;
    private final PacienteService pacientes;

    AgendaService(TurnoService turnos, TurnoRepository repo, ConsultorioRepository consultorios, Clock clock,
            PacienteService pacientes) {
        this.pacientes = pacientes;
        this.turnos = turnos;
        this.repo = repo;
        this.consultorios = consultorios;
        this.clock = clock;
    }

    /** {@code desde} y {@code hasta} son fechas locales del consultorio, ambas inclusivas. */
    @Transactional(readOnly = true)
    public List<TurnoResponse> agenda(LocalDate desde, LocalDate hasta) {
        if (hasta.isBefore(desde) || ChronoUnit.DAYS.between(desde, hasta) >= MAX_DIAS) {
            throw invalida("El rango debe ir de una fecha a otra igual o posterior, de hasta " + MAX_DIAS + " días.");
        }
        ZoneId zona = zona();
        Instant ahora = clock.instant();
        return repo.agenda(desde.atStartOfDay(zona).toInstant(), hasta.plusDays(1).atStartOfDay(zona).toInstant()).stream()
                .map(t -> TurnoResponse.de(t, zona, ahora)).toList();
    }

    /** Carga manual con origen {@code CONSULTORIO}; puede quedar fuera del horario de atención (RN-AG-07). */
    @Transactional
    public TurnoResponse crear(TurnoRequest req) {
        ZoneId zona = zona();
        Instant inicio = futuro(req.inicio(), zona);
        Turno t;
        try {
            t = turnos.crear(req.pacienteId(), req.prestacionId(), inicio, OrigenTurno.CONSULTORIO, req.esSobreturno());
        } catch (HorarioOcupadoException e) {
            throw new HorarioOcupadoException(true); // un sobreturno nunca choca: reintentarlo así siempre es posible
        }
        return respuesta(t.getId(), zona);
    }

    @Transactional
    public TurnoResponse cancelar(UUID id) {
        antesDelInicio(cargar(id));
        turnos.cancelar(id, CanceladoPor.CONSULTORIO);
        return respuesta(id, zona());
    }

    @Transactional
    public TurnoResponse reprogramar(UUID id, LocalDateTime nuevoInicio) {
        ZoneId zona = zona();
        Turno t = cargar(id);
        Instant inicio = futuro(nuevoInicio, zona);
        antesDelInicio(t);
        return respuesta(turnos.reprogramar(id, inicio).turno().getId(), zona);
    }

    /** Registro (desde el inicio) o corrección auditada; pedir el estado que ya tiene no cambia nada. */
    @Transactional
    public TurnoResponse asistencia(UUID id, TurnoEstado destino) {
        if (destino != TurnoEstado.ATENDIDO && destino != TurnoEstado.AUSENTE) {
            throw invalida("La asistencia es ATENDIDO o AUSENTE.");
        }
        TurnoEstado actual = cargar(id).getEstado();
        if (actual == TurnoEstado.ATENDIDO || actual == TurnoEstado.AUSENTE) {
            if (actual != destino) {
                turnos.corregirAsistencia(id, destino);
            }
        } else {
            turnos.registrarAsistencia(id, destino);
        }
        return respuesta(id, zona());
    }

    /** @throws ar.turnos.pacientes.PacienteNoEncontradoException si no existe o es de otro consultorio */
    @Transactional(readOnly = true)
    public FichaPacienteResponse ficha(UUID pacienteId) {
        PacienteResponse paciente = PacienteResponse.de(pacientes.obtener(pacienteId));
        ZoneId zona = zona();
        Instant ahora = clock.instant();
        return new FichaPacienteResponse(paciente, repo.countByPacienteIdAndEstado(pacienteId, TurnoEstado.AUSENTE),
                repo.delPaciente(pacienteId).stream().map(t -> TurnoResponse.de(t, zona, ahora)).toList());
    }

    private Turno cargar(UUID id) {
        return repo.findById(id).orElseThrow(TurnoNoEncontradoException::new);
    }

    /** RN-TU-04: el consultorio cancela o reprograma solo antes del inicio. */
    private void antesDelInicio(Turno t) {
        if (!clock.instant().isBefore(t.getInicio())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "El turno ya empezó: no se puede cancelar ni reprogramar.");
        }
    }

    private Instant futuro(LocalDateTime local, ZoneId zona) {
        Instant inicio = local.atZone(zona).toInstant();
        if (!inicio.isAfter(clock.instant())) {
            throw invalida("El inicio del turno tiene que ser posterior a ahora.");
        }
        return inicio;
    }

    private TurnoResponse respuesta(UUID id, ZoneId zona) {
        return TurnoResponse.de(repo.vista(id).orElseThrow(TurnoNoEncontradoException::new), zona, clock.instant());
    }

    private ZoneId zona() {
        return ZoneId.of(consultorios.findById(TenantContext.requerido()).orElseThrow().getZonaHoraria());
    }

    private static ResponseStatusException invalida(String detalle) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, detalle);
    }
}
