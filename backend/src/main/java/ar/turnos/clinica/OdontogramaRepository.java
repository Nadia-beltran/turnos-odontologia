package ar.turnos.clinica;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** JPQL sin SQL nativo: el filtro de tenant de {@code BaseTenantEntity} se aplica solo (RN-MT-01). */
public interface OdontogramaRepository extends JpaRepository<OdontogramaRegistro, UUID> {

    /**
     * Estado vigente (design D4): por cada pieza y cara, el último registro por fecha, desempatado por id.
     * Nunca se guarda: se deriva del historial.
     */
    @Query("""
            select r from OdontogramaRegistro r
            where r.pacienteId = :pacienteId
              and not exists (
                select 1 from OdontogramaRegistro s
                where s.pacienteId = r.pacienteId and s.pieza = r.pieza and s.cara = r.cara
                  and (s.registradoAt > r.registradoAt or (s.registradoAt = r.registradoAt and s.id > r.id)))
            order by r.pieza, r.cara
            """)
    List<OdontogramaRegistro> vigentes(@Param("pacienteId") UUID pacienteId);

    /** Todo el historial del paciente, por pieza y fecha. */
    @Query("""
            select r from OdontogramaRegistro r
            where r.pacienteId = :pacienteId
            order by r.pieza, r.registradoAt, r.id
            """)
    List<OdontogramaRegistro> todos(@Param("pacienteId") UUID pacienteId);

    /** Historial de una pieza, de todas sus caras, por fecha. */
    @Query("""
            select r from OdontogramaRegistro r
            where r.pacienteId = :pacienteId and r.pieza = :pieza
            order by r.registradoAt, r.id
            """)
    List<OdontogramaRegistro> historial(@Param("pacienteId") UUID pacienteId, @Param("pieza") short pieza);
}
