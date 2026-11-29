package ar.turnos.pacientes;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PacienteRepository extends JpaRepository<Paciente, UUID> {

    Optional<Paciente> findByDni(String dni);

    // shortcut: sin unaccent (las tildes distinguen), sumar la extensión si la recepción lo pide
    @Query("select p from Paciente p where lower(p.apellido) like concat(lower(:prefijo), '%') order by p.apellido, p.nombre")
    List<Paciente> buscarPorApellido(@Param("prefijo") String prefijo, Limit limite);
}
