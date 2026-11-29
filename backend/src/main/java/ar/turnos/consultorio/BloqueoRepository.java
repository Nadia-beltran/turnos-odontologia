package ar.turnos.consultorio;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface BloqueoRepository extends JpaRepository<Bloqueo, UUID> {

    List<Bloqueo> findAllByOrderByInicioAsc();
}
