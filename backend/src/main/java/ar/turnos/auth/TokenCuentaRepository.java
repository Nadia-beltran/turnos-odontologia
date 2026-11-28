package ar.turnos.auth;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface TokenCuentaRepository extends JpaRepository<TokenCuenta, UUID> {

    Optional<TokenCuenta> findByTokenHashAndTipo(String tokenHash, TipoToken tipo);

    /** Consumo atómico: devuelve 1 solo si nadie lo usó antes (design D4). */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update TokenCuenta t set t.usadoAt = :ahora where t.id = :id and t.usadoAt is null")
    int marcarUsado(@Param("id") UUID id, @Param("ahora") Instant ahora);
}
