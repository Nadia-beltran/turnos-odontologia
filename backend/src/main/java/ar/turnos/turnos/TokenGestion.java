package ar.turnos.turnos;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

import ar.turnos.shared.tenancy.BaseTenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

/** Token de gestión del turno: solo guarda el hash SHA-256 (RN-SG-01). Lleva consultorio (design D4). */
@Entity
@Table(name = "token_gestion")
public class TokenGestion extends BaseTenantEntity {

    @Id
    @UuidGenerator
    private UUID id;

    @Column(name = "turno_id", nullable = false, updatable = false)
    private UUID turnoId;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "token_hash", nullable = false, length = 64, updatable = false)
    private String tokenHash;

    @Column(name = "expira_at", nullable = false, updatable = false)
    private Instant expiraAt;

    @Column(name = "revocado_at")
    private Instant revocadoAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected TokenGestion() {
    }

    public TokenGestion(UUID turnoId, String tokenHash, Instant expiraAt) {
        this.turnoId = turnoId;
        this.tokenHash = tokenHash;
        this.expiraAt = expiraAt;
    }

    @PrePersist
    void alCrear() {
        createdAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getTurnoId() {
        return turnoId;
    }

    public Instant getExpiraAt() {
        return expiraAt;
    }

    public Instant getRevocadoAt() {
        return revocadoAt;
    }
}
