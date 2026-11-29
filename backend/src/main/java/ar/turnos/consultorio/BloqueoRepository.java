package ar.turnos.consultorio;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BloqueoRepository extends JpaRepository<Bloqueo, UUID> {

    List<Bloqueo> findAllByOrderByInicioAsc();

    /** Bloqueos que se superponen con [desde, hasta). */
    @Query("select b from Bloqueo b where b.inicio < :hasta and b.fin > :desde order by b.inicio")
    List<Bloqueo> findEntre(@Param("desde") Instant desde, @Param("hasta") Instant hasta);
}
