package ar.turnos.turnos;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import ar.turnos.consultorio.TurnoAfectado;

public interface TurnoRepository extends JpaRepository<Turno, UUID> {

    /** Turnos activos (RN-AG-01, sobreturnos incluidos) que se superponen con [desde, hasta), por inicio. */
    @Query("""
            select t from Turno t
            where t.estado not in (ar.turnos.turnos.TurnoEstado.CANCELADO, ar.turnos.turnos.TurnoEstado.REPROGRAMADO)
              and t.inicio < :hasta and t.fin > :desde
            order by t.inicio
            """)
    List<Turno> activosEntre(@Param("desde") Instant desde, @Param("hasta") Instant hasta);

    /** Lo mismo, proyectado a lo mínimo que ve el consultorio al crear un bloqueo (design D11). */
    @Query("""
            select new ar.turnos.consultorio.TurnoAfectado(t.id, t.inicio, concat(p.nombre, ' ', p.apellido), pr.nombre)
            from Turno t, ar.turnos.pacientes.Paciente p, ar.turnos.consultorio.Prestacion pr
            where p.id = t.pacienteId and pr.id = t.prestacionId
              and t.estado not in (ar.turnos.turnos.TurnoEstado.CANCELADO, ar.turnos.turnos.TurnoEstado.REPROGRAMADO)
              and t.inicio < :fin and t.fin > :inicio
            order by t.inicio
            """)
    List<TurnoAfectado> afectadosEntre(@Param("inicio") Instant inicio, @Param("fin") Instant fin);

    String VISTA = """
            select new ar.turnos.turnos.TurnoVista(t.id, t.inicio, t.fin, t.estado, t.esSobreturno, t.origen,
                   p.id, p.nombre, p.apellido, pr.id, pr.nombre)
            from Turno t, ar.turnos.pacientes.Paciente p, ar.turnos.consultorio.Prestacion pr
            where p.id = t.pacienteId and pr.id = t.prestacionId
            """;

    /** Agenda (C-12): turnos activos cuyo inicio cae en [desde, hasta), por inicio. */
    @Query(VISTA + """
              and t.estado not in (ar.turnos.turnos.TurnoEstado.CANCELADO, ar.turnos.turnos.TurnoEstado.REPROGRAMADO)
              and t.inicio >= :desde and t.inicio < :hasta
            order by t.inicio
            """)
    List<TurnoVista> agenda(@Param("desde") Instant desde, @Param("hasta") Instant hasta);

    @Query(VISTA + " and t.id = :id")
    Optional<TurnoVista> vista(@Param("id") UUID id);

    /** Todos los turnos del paciente, del más reciente al más antiguo. */
    @Query(VISTA + " and t.pacienteId = :pacienteId order by t.inicio desc")
    List<TurnoVista> delPaciente(@Param("pacienteId") UUID pacienteId);

    /** Reservas online creadas desde {@code desde}, de cualquier estado (RN-PL-01). */
    @Query("select count(t) from Turno t where t.origen = ar.turnos.turnos.OrigenTurno.ONLINE and t.createdAt >= :desde")
    long countOnlineCreadosDesde(@Param("desde") Instant desde);

    /** Turnos online futuros, RESERVADO o CONFIRMADO, del paciente (RN-RE-03). */
    @Query("""
            select count(t) from Turno t
            where t.pacienteId = :pacienteId and t.origen = ar.turnos.turnos.OrigenTurno.ONLINE
              and t.estado in (ar.turnos.turnos.TurnoEstado.RESERVADO, ar.turnos.turnos.TurnoEstado.CONFIRMADO)
              and t.inicio > :ahora
            """)
    long countActivosFuturosOnline(@Param("pacienteId") UUID pacienteId, @Param("ahora") Instant ahora);

    long countByPacienteIdAndEstado(UUID pacienteId, TurnoEstado estado);

    /** Reporte de ausentismo (C-21): cantidad por estado y por quién canceló, de los turnos con inicio en [desde, hasta). */
    @Query("select t.estado, t.canceladoPor, count(t) from Turno t where t.inicio >= :desde and t.inicio < :hasta group by t.estado, t.canceladoPor")
    List<Object[]> conteoPorEstado(@Param("desde") Instant desde, @Param("hasta") Instant hasta);
}
