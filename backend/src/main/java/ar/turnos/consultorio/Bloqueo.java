package ar.turnos.consultorio;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.UuidGenerator;

import ar.turnos.shared.tenancy.BaseTenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

/** Bloqueo de la agenda (feriado, vacaciones u otro). Instantes en UTC (RN-EX-02). */
@Entity
@Table(name = "bloqueo")
public class Bloqueo extends BaseTenantEntity {

    @Id
    @UuidGenerator
    private UUID id;

    @Column(nullable = false)
    private Instant inicio;

    @Column(nullable = false)
    private Instant fin;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TipoBloqueo tipo;

    @Column(length = 120)
    private String motivo;

    @Column(name = "creado_por")
    private UUID creadoPor;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Bloqueo() {
    }

    public Bloqueo(Instant inicio, Instant fin, TipoBloqueo tipo, String motivo, UUID creadoPor) {
        this.inicio = inicio;
        this.fin = fin;
        this.tipo = tipo;
        this.motivo = motivo;
        this.creadoPor = creadoPor;
    }

    @PrePersist
    void alCrear() {
        createdAt = updatedAt = Instant.now();
    }

    @PreUpdate
    void alModificar() {
        updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public Instant getInicio() {
        return inicio;
    }

    public Instant getFin() {
        return fin;
    }

    public TipoBloqueo getTipo() {
        return tipo;
    }

    public String getMotivo() {
        return motivo;
    }

    public UUID getCreadoPor() {
        return creadoPor;
    }
}
