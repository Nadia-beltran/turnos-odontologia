package ar.turnos.clinica;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.UuidGenerator;

import ar.turnos.shared.tenancy.BaseTenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Evolución clínica: append-only (RN-CL-01, design D6). Una rectificación es una evolución nueva que apunta a la
 * anterior con {@code rectificaId}. El {@code texto} es dato de salud: nunca va a logs ni a auditoría.
 */
@Entity
@Immutable
@Table(name = "evolucion_clinica")
public class EvolucionClinica extends BaseTenantEntity {

    @Id
    @UuidGenerator
    private UUID id;

    @Column(name = "paciente_id", nullable = false, updatable = false)
    private UUID pacienteId;

    @Column(name = "turno_id", updatable = false)
    private UUID turnoId;

    @Column(nullable = false, updatable = false, columnDefinition = "text")
    private String texto;

    @Column(name = "autor_id", nullable = false, updatable = false)
    private UUID autorId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "rectifica_id", updatable = false)
    private UUID rectificaId;

    protected EvolucionClinica() {
    }

    public EvolucionClinica(UUID pacienteId, UUID turnoId, String texto, UUID autorId, Instant createdAt,
            UUID rectificaId) {
        this.pacienteId = pacienteId;
        this.turnoId = turnoId;
        this.texto = texto;
        this.autorId = autorId;
        this.createdAt = createdAt;
        this.rectificaId = rectificaId;
    }

    public UUID getId() {
        return id;
    }

    public UUID getPacienteId() {
        return pacienteId;
    }

    public UUID getTurnoId() {
        return turnoId;
    }

    public String getTexto() {
        return texto;
    }

    public UUID getAutorId() {
        return autorId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public UUID getRectificaId() {
        return rectificaId;
    }
}
