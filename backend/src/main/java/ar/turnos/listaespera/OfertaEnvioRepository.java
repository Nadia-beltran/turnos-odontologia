package ar.turnos.listaespera;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface OfertaEnvioRepository extends JpaRepository<OfertaEnvio, UUID> {

    Optional<OfertaEnvio> findByTokenHash(String tokenHash);

    List<OfertaEnvio> findByOfertaId(UUID ofertaId);
}
