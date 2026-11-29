package ar.turnos.agenda;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ar.turnos.consultorio.BloqueoRepository;
import ar.turnos.consultorio.Consultorio;
import ar.turnos.consultorio.HorarioAtencionRepository;
import ar.turnos.consultorio.Prestacion;
import ar.turnos.turnos.TurnoService;

/**
 * Horarios disponibles de un consultorio (RN-AG-04, RN-AG-05). Debe ejecutarse dentro de {@code TenantContext} del mismo
 * consultorio: las franjas, bloqueos y turnos salen filtrados por tenant.
 */
@Service
public class DisponibilidadService {

    private final HorarioAtencionRepository horarios;
    private final BloqueoRepository bloqueos;
    private final TurnoService turnos;
    private final Clock clock;

    public DisponibilidadService(HorarioAtencionRepository horarios, BloqueoRepository bloqueos, TurnoService turnos, Clock clock) {
        this.horarios = horarios;
        this.bloqueos = bloqueos;
        this.turnos = turnos;
        this.clock = clock;
    }

    /** Inicios disponibles (UTC, ordenados); {@code desde} y {@code hasta} son fechas locales del consultorio, inclusivas. */
    @Transactional(readOnly = true)
    public List<Instant> calcular(Consultorio consultorio, Prestacion prestacion, LocalDate desde, LocalDate hasta) {
        ZoneId zona = ZoneId.of(consultorio.getZonaHoraria());
        // un día de margen a cada lado cubre turnos y bloqueos que cruzan la medianoche local
        Instant desdeUtc = desde.minusDays(1).atStartOfDay(zona).toInstant();
        Instant hastaUtc = hasta.plusDays(2).atStartOfDay(zona).toInstant();
        List<Intervalo> bloqueados = bloqueos.findEntre(desdeUtc, hastaUtc).stream()
                .map(b -> new Intervalo(b.getInicio(), b.getFin())).toList();
        List<Intervalo> ocupados = turnos.turnosActivosEntre(desdeUtc, hastaUtc).stream()
                .map(t -> new Intervalo(t.getInicio(), t.getFin())).toList();
        return CalculadorDisponibilidad.calcular(zona, horarios.findAllByOrderByDiaSemanaAscHoraInicioAsc(), bloqueados, ocupados,
                prestacion.getDuracionMin(), desde, hasta, clock.instant(), consultorio.getAnticipacionMinimaReservaMin(),
                consultorio.getHorizonteReservaDias());
    }
}
