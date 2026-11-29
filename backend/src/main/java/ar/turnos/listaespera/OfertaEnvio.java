package ar.turnos.listaespera;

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

/** Envío de una oferta a una inscripción, con su token propio (solo el hash, SU-04 y RN-SG-01). */
@Entity
@Table(name = "oferta_envio")
public class OfertaEnvio extends BaseTenantEntity {

    @Id
    @UuidGenerator
    private UUID id;

    @Column(name = "oferta_id", nullable = false, updatable = false)
    private UUID ofertaId;

    @Column(name = "inscripcion_id", nullable = false, updatable = false)
    private UUID inscripcionId;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "token_hash", nullable = false, updatable = false, length = 64)
    private String tokenHash;

    @Column(name = "enviado_at", nullable = false, updatable = false)
    private Instant enviadoAt;

    @Column(name = "aceptado_at")
    private Instant aceptadoAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected OfertaEnvio() {
    }

    public OfertaEnvio(UUID ofertaId, UUID inscripcionId, String tokenHash, Instant enviadoAt) {
        this.ofertaId = ofertaId;
        this.inscripcionId = inscripcionId;
        this.tokenHash = tokenHash;
        this.enviadoAt = enviadoAt;
    }

    @PrePersist
    void alCrear() {
        createdAt = Instant.now();
    }

    /** Idempotente: solo registra la primera aceptación. */
    public void aceptar(Instant ahora) {
        if (aceptadoAt == null) {
            aceptadoAt = ahora;
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getOfertaId() {
        return ofertaId;
    }

    public UUID getInscripcionId() {
        return inscripcionId;
    }

    public Instant getEnviadoAt() {
        return enviadoAt;
    }

    public Instant getAceptadoAt() {
        return aceptadoAt;
    }
}
