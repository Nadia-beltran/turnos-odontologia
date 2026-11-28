package ar.turnos.auth;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

/**
 * Token de verificación o recuperación; solo se guarda el hash SHA-256 (RN-SG-01). Sin filtro de tenant: es una tabla
 * de soporte de identidad y se busca por hash antes de conocer el consultorio (design D4).
 */
@Entity
@Table(name = "token_cuenta")
public class TokenCuenta {

    @Id
    @UuidGenerator
    private UUID id;

    @Column(name = "usuario_id", nullable = false, updatable = false)
    private UUID usuarioId;

    @Column(name = "consultorio_id", updatable = false)
    private UUID consultorioId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30, updatable = false)
    private TipoToken tipo;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "token_hash", nullable = false, length = 64, updatable = false)
    private String tokenHash;

    @Column(name = "expira_at", nullable = false, updatable = false)
    private Instant expiraAt;

    @Column(name = "usado_at")
    private Instant usadoAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected TokenCuenta() {
    }

    TokenCuenta(UUID usuarioId, UUID consultorioId, TipoToken tipo, String tokenHash, Instant expiraAt) {
        this.usuarioId = usuarioId;
        this.consultorioId = consultorioId;
        this.tipo = tipo;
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

    public UUID getUsuarioId() {
        return usuarioId;
    }

    public UUID getConsultorioId() {
        return consultorioId;
    }

    public TipoToken getTipo() {
        return tipo;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public Instant getExpiraAt() {
        return expiraAt;
    }

    public Instant getUsadoAt() {
        return usadoAt;
    }
}
