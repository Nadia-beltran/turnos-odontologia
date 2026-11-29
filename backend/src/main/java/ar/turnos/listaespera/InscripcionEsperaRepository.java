package ar.turnos.listaespera;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InscripcionEsperaRepository extends JpaRepository<InscripcionEspera, UUID> {

    Optional<InscripcionEspera> findByTokenBajaHash(String tokenBajaHash);

    boolean existsByPacienteIdAndEstado(UUID pacienteId, EstadoInscripcion estado);

    List<InscripcionEspera> findByEstadoOrderByCreatedAtAsc(EstadoInscripcion estado);

    /**
     * Compatibles con un horario liberado (RN-LE-02): día local en el rango, paciente distinto, prestación elegida activa,
     * reservable online y que entre en {@code minutos}. Sin prestación elegida se usa la liberada, que ya entra por
     * definición. Las más antiguas primero; el tope va en {@code tope}.
     */
    @Query("""
            select i from InscripcionEspera i
            left join Prestacion p on p.id = i.prestacionId
            where i.estado = ar.turnos.listaespera.EstadoInscripcion.ACTIVA
              and i.fechaDesde <= :dia and i.fechaHasta >= :dia
              and i.pacienteId <> :liberador
              and (i.prestacionId is null
                   or (p.activa = true and p.reservableOnline = true and p.duracionMin <= :minutos))
            order by i.createdAt
            """)
    List<InscripcionEspera> compatibles(@Param("dia") LocalDate dia, @Param("liberador") UUID liberador,
            @Param("minutos") int minutos, Pageable tope);

    /**
     * Ids de las activas cuyo {@code fecha_hasta} ya pasó en la zona de su consultorio (RN-LE-07); se usa en modo sistema. La
     * hora sale del reloj de la aplicación, no de la base, para poder fijarla en los tests.
     */
    @Query(value = """
            select i.id from inscripcion_espera i join consultorio c on c.id = i.consultorio_id
            where i.estado = 'ACTIVA' and i.fecha_hasta < cast(cast(:ahora as timestamptz) at time zone c.zona_horaria as date)
            """, nativeQuery = true)
    List<UUID> vencidas(@Param("ahora") java.time.Instant ahora);

    /** Panel (US-053): activas con el nombre del paciente y la prestación elegida, de la más antigua a la más nueva. */
    @Query("""
            select new ar.turnos.listaespera.InscripcionPanel(i.id, p.id, p.nombre, p.apellido, pr.nombre, i.fechaDesde, i.fechaHasta, i.createdAt)
            from InscripcionEspera i
            join ar.turnos.pacientes.Paciente p on p.id = i.pacienteId
            left join Prestacion pr on pr.id = i.prestacionId
            where i.estado = ar.turnos.listaespera.EstadoInscripcion.ACTIVA
            order by i.createdAt
            """)
    List<InscripcionPanel> activasParaElPanel();
}
