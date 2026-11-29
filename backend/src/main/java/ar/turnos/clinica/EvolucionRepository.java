package ar.turnos.clinica;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** JPQL sin SQL nativo: el filtro de tenant se aplica solo (RN-MT-01). */
public interface EvolucionRepository extends JpaRepository<EvolucionClinica, UUID> {

    /** Evoluciones del paciente en orden cronológico. */
    @Query("""
            select e from EvolucionClinica e
            where e.pacienteId = :pacienteId
            order by e.createdAt, e.id
            """)
    List<EvolucionClinica> cronologicas(@Param("pacienteId") UUID pacienteId);

    /** Ids ya rectificados: "rectificada" se deriva de que otra fila la referencie, nunca se marca (design D5). */
    @Query("""
            select e.rectificaId from EvolucionClinica e
            where e.pacienteId = :pacienteId and e.rectificaId is not null
            """)
    List<UUID> idsRectificados(@Param("pacienteId") UUID pacienteId);

    /**
     * Lectura de solo lectura de {@code turno} (design D8, Open Question 4): el turno existe, es de este paciente y de
     * este consultorio (filtro de tenant de {@code Turno}). No modifica nada de {@code turnos}.
     */
    @Query("""
            select count(t) > 0 from ar.turnos.turnos.Turno t
            where t.id = :turnoId and t.pacienteId = :pacienteId
            """)
    boolean turnoEsDelPaciente(@Param("turnoId") UUID turnoId, @Param("pacienteId") UUID pacienteId);
}
