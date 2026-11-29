package ar.turnos.consultorio;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PrestacionRepository extends JpaRepository<Prestacion, UUID> {

    List<Prestacion> findAllByOrderByNombreAsc();

    /** Catalogo publico: activas y reservables online (RN-RE-02). */
    List<Prestacion> findByActivaTrueAndReservableOnlineTrueOrderByNombreAsc();

    Optional<Prestacion> findByIdAndActivaTrueAndReservableOnlineTrue(UUID id);

    boolean existsByNombre(String nombre);

    boolean existsByNombreAndIdNot(String nombre, UUID id);
}
