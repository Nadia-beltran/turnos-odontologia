package ar.turnos.consultorio;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;

public interface ConsultorioRepository extends JpaRepository<Consultorio, UUID> {

    boolean existsBySlug(String slug);

    Optional<Consultorio> findBySlug(String slug);

    boolean existsBySlugAndIdNot(String slug, UUID id);

    /** Bloquea la fila del consultorio hasta el fin de la transacción (serializa reemplazos del horario). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Consultorio c where c.id = :id")
    Optional<Consultorio> findByIdForUpdate(UUID id);
}
