package ar.turnos.turnos.gestion;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ar.turnos.agenda.DisponibilidadService;
import ar.turnos.consultorio.Consultorio;
import ar.turnos.consultorio.ConsultorioRepository;
import ar.turnos.consultorio.Prestacion;
import ar.turnos.consultorio.PrestacionRepository;
import ar.turnos.shared.tenancy.TenantContext;
import ar.turnos.turnos.CanceladoPor;
import ar.turnos.turnos.HorarioOcupadoException;
import ar.turnos.turnos.OrigenCambio;
import ar.turnos.turnos.Turno;
import ar.turnos.turnos.TurnoEstado;
import ar.turnos.turnos.TurnoNoEncontradoException;
import ar.turnos.turnos.TurnoRepository;
import ar.turnos.turnos.TurnoService;
import ar.turnos.turnos.TurnoService.Reprogramacion;
import ar.turnos.turnos.VentanaGestion;
import ar.turnos.turnos.gestion.GestionTurnoResponse.ConsultorioContacto;
import ar.turnos.turnos.publico.Contacto;

/**
 * Gestión del turno por el paciente con su link (C-15). Todo método corre dentro del {@code TenantContext} del consultorio
 * del token (RN-MT-02); las reglas de estado siguen siendo de {@link TurnoService}.
 */
@Service
public class GestionTurnoService {

    private final TurnoRepository turnos;
    private final TurnoService turnoService;
    private final PrestacionRepository prestaciones;
    private final ConsultorioRepository consultorios;
    private final DisponibilidadService disponibilidad;
    private final Clock clock;

    GestionTurnoService(TurnoRepository turnos, TurnoService turnoService, PrestacionRepository prestaciones,
            ConsultorioRepository consultorios, DisponibilidadService disponibilidad, Clock clock) {
        this.turnos = turnos;
        this.turnoService = turnoService;
        this.prestaciones = prestaciones;
        this.consultorios = consultorios;
        this.disponibilidad = disponibilidad;
        this.clock = clock;
    }

    /** Contacto del consultorio de un token revocado o vencido; es el único dato que se muestra sin turno vigente. */
    public Contacto contactoDe(UUID consultorioId) {
        return TenantContext.ejecutarCon(consultorioId, () -> consultorios.findById(consultorioId))
                .map(GestionTurnoService::contacto).orElse(null);
    }

    @Transactional(readOnly = true)
    public GestionTurnoResponse consultar(UUID turnoId) {
        return vista(cargar(turnoId));
    }

    /** Idempotente: {@code TurnoService.confirmar} no audita si ya estaba confirmado. Un turno cancelado da 409. */
    @Transactional
    public GestionTurnoResponse confirmar(UUID turnoId) {
        return vista(turnoService.confirmar(turnoId, OrigenCambio.LINK_PACIENTE));
    }

    /** El chequeo de idempotencia va antes del de plazo: un reintento tras el límite no debe responder 409 (D4). */
    @Transactional
    public GestionTurnoResponse cancelar(UUID turnoId) {
        Turno t = cargar(turnoId);
        if (t.getEstado() == TurnoEstado.CANCELADO) {
            return vista(t);
        }
        exigirPlazo(t);
        return vista(turnoService.cancelar(turnoId, CanceladoPor.PACIENTE, OrigenCambio.LINK_PACIENTE));
    }

    /**
     * Reprograma con la misma prestación a un horario que las reglas públicas de reserva ofrezcan. Cualquier rechazo revierte
     * todo: el original queda intacto y su token vigente (D5).
     */
    @Transactional
    public ReprogramacionResponse reprogramar(UUID turnoId, Instant nuevoInicio) {
        Turno t = cargar(turnoId);
        exigirPlazo(t);
        Consultorio c = consultorio(t);
        Prestacion prestacion = prestaciones.findByIdAndActivaTrueAndReservableOnlineTrue(t.getPrestacionId())
                .orElseThrow(() -> GestionRechazadaException.prestacionNoReservable(contacto(c)));
        LocalDate dia = nuevoInicio.atZone(ZoneId.of(c.getZonaHoraria())).toLocalDate();
        if (!disponibilidad.calcular(c, prestacion, dia, dia).contains(nuevoInicio)) {
            throw new HorarioOcupadoException();
        }
        Reprogramacion r = turnoService.reprogramar(turnoId, nuevoInicio, OrigenCambio.LINK_PACIENTE);
        ZoneId zona = ZoneId.of(c.getZonaHoraria());
        Turno nuevo = r.turno();
        return new ReprogramacionResponse(nuevo.getEstado().name(), nuevo.getInicio().atZone(zona).toOffsetDateTime(),
                nuevo.getFin().atZone(zona).toOffsetDateTime(), prestacion.getId(), prestacion.getNombre());
    }

    private void exigirPlazo(Turno t) {
        if (!VentanaGestion.permiteModificar(t.getInicio(), clock.instant())) {
            throw GestionRechazadaException.fueraDePlazo(contacto(consultorio(t)));
        }
    }

    private GestionTurnoResponse vista(Turno t) {
        Consultorio c = consultorio(t);
        ZoneId zona = ZoneId.of(c.getZonaHoraria());
        Prestacion p = prestaciones.findById(t.getPrestacionId()).orElseThrow(TurnoNoEncontradoException::new);
        return new GestionTurnoResponse(t.getEstado().name(), t.getInicio().atZone(zona).toOffsetDateTime(),
                t.getFin().atZone(zona).toOffsetDateTime(), p.getId(), p.getNombre(),
                t.getInicio().minus(VentanaGestion.ANTICIPACION).atZone(zona).toOffsetDateTime(),
                new ConsultorioContacto(c.getNombre(), c.getDireccion(), c.getTelefono(), c.getEmailContacto(),
                        c.getZonaHoraria(), c.getSlug()),
                AccionesPermitidas.de(t.getEstado(), t.getInicio(), clock.instant()));
    }

    private Turno cargar(UUID turnoId) {
        return turnos.findById(turnoId).orElseThrow(TurnoNoEncontradoException::new);
    }

    private Consultorio consultorio(Turno t) {
        return consultorios.findById(t.getConsultorioId()).orElseThrow();
    }

    private static Contacto contacto(Consultorio c) {
        return new Contacto(c.getTelefono(), c.getEmailContacto());
    }
}
