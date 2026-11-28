package ar.turnos.consultorio;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SillonRepository extends JpaRepository<Sillon, UUID> {
}
