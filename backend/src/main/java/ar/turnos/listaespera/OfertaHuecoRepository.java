package ar.turnos.listaespera;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OfertaHuecoRepository extends JpaRepository<OfertaHueco, UUID> {

    boolean existsByTurnoLiberadoId(UUID turnoLiberadoId);

    /** Ids de las abiertas con vencimiento cumplido, para el tick (modo sistema). */
    @Query("select o.id from OfertaHueco o where o.estado = ar.turnos.listaespera.EstadoOferta.ABIERTA and o.expiraAt <= :ahora")
    List<UUID> idsVencidas(@Param("ahora") Instant ahora);

    /** Panel (US-053): ofertas cuyo inicio es desde {@code desde}, por inicio, con la cantidad de envíos. */
    @Query("""
            select new ar.turnos.listaespera.OfertaPanel(o.id, o.inicio, o.fin, pr.nombre, o.estado, o.turnoAsignadoId,
                   (select count(e) from OfertaEnvio e where e.ofertaId = o.id))
            from OfertaHueco o join Prestacion pr on pr.id = o.prestacionId
            where o.inicio >= :desde
            order by o.inicio
            """)
    List<OfertaPanel> desdeParaElPanel(@Param("desde") Instant desde);

    /** Reporte de ausentismo (C-21): ofertas por estado con inicio del horario en [desde, hasta). */
    @Query("select o.estado, count(o) from OfertaHueco o where o.inicio >= :desde and o.inicio < :hasta group by o.estado")
    List<Object[]> conteoPorEstado(@Param("desde") Instant desde, @Param("hasta") Instant hasta);
}
