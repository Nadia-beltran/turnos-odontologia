package ar.turnos.turnos.publico;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ar.turnos.agenda.DisponibilidadService;
import ar.turnos.consultorio.Consultorio;
import ar.turnos.consultorio.EstadoConsultorio;
import ar.turnos.consultorio.PlanConsultorio;
import ar.turnos.consultorio.Prestacion;
import ar.turnos.consultorio.PrestacionRepository;
import ar.turnos.pacientes.Dni;
import ar.turnos.pacientes.Paciente;
import ar.turnos.pacientes.PacienteService;
import ar.turnos.turnos.OrigenTurno;
import ar.turnos.turnos.PrestacionNoEncontradaException;
import ar.turnos.turnos.Turno;
import ar.turnos.turnos.TurnoRepository;
import ar.turnos.turnos.TurnoService;

/**
 * Lecturas y reserva públicas (C-14). Todo método debe ejecutarse dentro de {@code TenantContext} del consultorio
 * resuelto por slug: los repositorios filtran por tenant y nada acepta un consultorio del cliente (RN-MT-02).
 */
@Service
public class ReservaPublicaService {

    static final int MAX_TURNOS_ONLINE_POR_DNI = 2;
    static final int MAX_ALTERNATIVAS = 5;
    static final int DIAS_ALTERNATIVAS = 7;

    private final PrestacionRepository prestaciones;
    private final DisponibilidadService disponibilidad;
    private final PacienteService pacientes;
    private final TurnoService turnoService;
    private final TurnoRepository turnos;
    private final Clock clock;
    private final int limiteGratuito;

    ReservaPublicaService(PrestacionRepository prestaciones, DisponibilidadService disponibilidad, PacienteService pacientes,
            TurnoService turnoService, TurnoRepository turnos, Clock clock,
            @Value("${app.plan.gratuito.reservas-online-mes}") int limiteGratuito) {
        this.prestaciones = prestaciones;
        this.disponibilidad = disponibilidad;
        this.pacientes = pacientes;
        this.turnoService = turnoService;
        this.turnos = turnos;
        this.clock = clock;
        this.limiteGratuito = limiteGratuito;
    }

    @Transactional(readOnly = true)
    public ConsultorioPublicoResponse consultorio(Consultorio c) {
        return new ConsultorioPublicoResponse(c.getNombre(), c.getDireccion(), c.getTelefono(), c.getEmailContacto(),
                c.getZonaHoraria(), aceptaReservas(c));
    }

    @Transactional(readOnly = true)
    public List<PrestacionPublicaResponse> prestaciones() {
        return prestaciones.findByActivaTrueAndReservableOnlineTrueOrderByNombreAsc().stream()
                .map(p -> new PrestacionPublicaResponse(p.getId(), p.getNombre(), p.getDuracionMin())).toList();
    }

    @Transactional(readOnly = true)
    public List<OffsetDateTime> disponibilidad(Consultorio c, UUID prestacionId, LocalDate desde, LocalDate hasta) {
        Prestacion p = reservable(prestacionId);
        if (!aceptaReservas(c)) {
            return List.of();
        }
        return aOffset(c, disponibilidad.calcular(c, p, desde, hasta));
    }

    /** Hasta 5 inicios libres desde el día pedido y los 7 siguientes, sin el pedido (RN-RE-05). */
    @Transactional(readOnly = true)
    public List<OffsetDateTime> alternativas(Consultorio c, UUID prestacionId, Instant pedido) {
        LocalDate dia = pedido.atZone(ZoneId.of(c.getZonaHoraria())).toLocalDate();
        List<Instant> libres = disponibilidad.calcular(c, reservable(prestacionId), dia, dia.plusDays(DIAS_ALTERNATIVAS));
        return aOffset(c, ReglasReserva.alternativas(libres, pedido, MAX_ALTERNATIVAS));
    }

    /** Crea el turno {@code ONLINE} en una sola transacción: cualquier rechazo revierte también el contacto actualizado. */
    @Transactional
    public ReservaResponse reservar(Consultorio c, ReservaRequest req) {
        String dni = Dni.normalizar(req.dni());
        if (!aceptaReservas(c)) {
            throw ReservaRechazadaException.reservasNoDisponibles(contacto(c));
        }
        Prestacion prestacion = reservable(req.prestacionId());
        ZoneId zona = ZoneId.of(c.getZonaHoraria());
        Instant inicio = req.inicio().toInstant();
        LocalDate dia = inicio.atZone(zona).toLocalDate();
        if (!disponibilidad.calcular(c, prestacion, dia, dia).contains(inicio)) {
            throw new HorarioNoDisponibleException();
        }
        Paciente paciente = resolverPaciente(c, dni, req.nombre(), req.apellido(), req.email(), req.telefono());
        // shortcut: dos reservas simultáneas del mismo DNI pueden pasar ambas este conteo (antiabuso, no integridad); si importa, contar después de tomar el lock del sillón.
        if (turnos.countActivosFuturosOnline(paciente.getId(), clock.instant()) >= MAX_TURNOS_ONLINE_POR_DNI) {
            throw ReservaRechazadaException.limiteDeTurnos();
        }
        Turno t = turnoService.crear(paciente.getId(), prestacion.getId(), inicio, OrigenTurno.ONLINE, false);
        return new ReservaResponse(t.getId(), t.getInicio().atZone(zona).toOffsetDateTime(),
                t.getFin().atZone(zona).toOffsetDateTime(), prestacion.getNombre());
    }

    /**
     * RN-RE-04: el DNI existente se reusa si el apellido coincide (y se actualiza el contacto); si no, se crea. Lo usan la
     * reserva online y la inscripción en lista de espera (C-17). Debe correr dentro de una transacción y del tenant del consultorio.
     *
     * @param dni ya normalizado
     * @throws ReservaRechazadaException si el DNI existe con otro apellido
     */
    public Paciente resolverPaciente(Consultorio c, String dni, String nombre, String apellido, String email, String telefono) {
        Optional<Paciente> existente = pacientes.buscarPorDni(dni);
        if (existente.isEmpty()) {
            return pacientes.alta(dni, nombre.strip(), apellido.strip(), email.strip(), telefono.strip(), null);
        }
        Paciente p = existente.get();
        if (!ReglasReserva.apellidoIgual(p.getApellido(), apellido)) {
            throw ReservaRechazadaException.apellidoNoCoincide(contacto(c));
        }
        return pacientes.actualizarContacto(p.getId(), p.getNombre(), p.getApellido(), email.strip(), telefono.strip(),
                p.getFechaNacimiento());
    }

    private Prestacion reservable(UUID id) {
        return prestaciones.findByIdAndActivaTrueAndReservableOnlineTrue(id).orElseThrow(PrestacionNoEncontradaException::new);
    }

    private boolean aceptaReservas(Consultorio c) {
        // solo se cuenta cuando el plan lo exige: evita una consulta en cada lectura de un consultorio pago o inactivo
        long delMes = c.getEstado() == EstadoConsultorio.ACTIVO && c.getPlan() == PlanConsultorio.GRATUITO
                ? turnos.countOnlineCreadosDesde(ReglasReserva.inicioDelMes(clock.instant(), ZoneId.of(c.getZonaHoraria()))) : 0;
        return ReglasReserva.aceptaReservas(c.getEstado(), c.getPlan(), delMes, limiteGratuito);
    }

    private static Contacto contacto(Consultorio c) {
        return new Contacto(c.getTelefono(), c.getEmailContacto());
    }

    private static List<OffsetDateTime> aOffset(Consultorio c, List<Instant> inicios) {
        ZoneId zona = ZoneId.of(c.getZonaHoraria());
        return inicios.stream().map(i -> i.atZone(zona).toOffsetDateTime()).toList();
    }
}
