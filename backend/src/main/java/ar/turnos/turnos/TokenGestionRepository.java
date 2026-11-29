package ar.turnos.turnos;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface TokenGestionRepository extends JpaRepository<TokenGestion, UUID> {

    Optional<TokenGestion> findByTokenHash(String tokenHash);

    /** El filtro de tenant también se aplica a este UPDATE masivo en JPQL (C-04). */
    @Modifying(flushAutomatically = true)
    @Query("update TokenGestion t set t.revocadoAt = :ahora where t.turnoId = :turnoId and t.revocadoAt is null")
    int revocarVigente(@Param("turnoId") UUID turnoId, @Param("ahora") Instant ahora);
}
