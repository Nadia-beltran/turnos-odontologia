package ar.turnos.turnos;

import java.time.Instant;
import java.util.List;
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
}
