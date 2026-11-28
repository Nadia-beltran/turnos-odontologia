package ar.turnos.consultorio;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ConsultorioRepository extends JpaRepository<Consultorio, UUID> {

    boolean existsBySlug(String slug);
}
