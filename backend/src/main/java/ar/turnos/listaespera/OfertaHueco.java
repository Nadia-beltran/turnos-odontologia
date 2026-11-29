package ar.turnos.listaespera;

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
import jakarta.persistence.Version;

/** Horario liberado que se ofrece a la lista de espera. {@code @Version} cierra la carrera de dos aceptaciones (design D1, D6). */
@Entity
@Table(name = "oferta_hueco")
public class OfertaHueco extends BaseTenantEntity {

    @Id
    @UuidGenerator
    private UUID id;

    @Column(name = "sillon_id", nullable = false, updatable = false)
    private UUID sillonId;

    @Column(name = "turno_liberado_id", nullable = false, updatable = false)
    private UUID turnoLiberadoId;

    @Column(name = "prestacion_id", nullable = false, updatable = false)
    private UUID prestacionId;

    @Column(nullable = false, updatable = false)
    private Instant inicio;

    @Column(nullable = false, updatable = false)
    private Instant fin;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoOferta estado = EstadoOferta.ABIERTA;

    @Column(name = "turno_asignado_id")
    private UUID turnoAsignadoId;

    @Column(name = "expira_at", nullable = false, updatable = false)
    private Instant expiraAt;

    @Version
    private int version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected OfertaHueco() {
    }

    public OfertaHueco(UUID sillonId, UUID turnoLiberadoId, UUID prestacionId, Instant inicio, Instant fin, Instant expiraAt) {
        this.sillonId = sillonId;
        this.turnoLiberadoId = turnoLiberadoId;
        this.prestacionId = prestacionId;
        this.inicio = inicio;
        this.fin = fin;
        this.expiraAt = expiraAt;
    }

    @PrePersist
    void alCrear() {
        createdAt = updatedAt = Instant.now();
    }

    @PreUpdate
    void alModificar() {
        updatedAt = Instant.now();
    }

    /** ABIERTA → TOMADA con el turno asignado (RN-LE-03). */
    public void tomar(UUID turnoId) {
        desdeAbierta(EstadoOferta.TOMADA, "tomar");
        turnoAsignadoId = turnoId;
    }

    /** ABIERTA → ANULADA: el horario lo ocupó otro canal (SU-05). */
    public void anular() {
        desdeAbierta(EstadoOferta.ANULADA, "anular");
    }

    /** ABIERTA → EXPIRADA (RN-LE-05). */
    public void expirar() {
        desdeAbierta(EstadoOferta.EXPIRADA, "expirar");
    }

    private void desdeAbierta(EstadoOferta destino, String intento) {
        if (estado != EstadoOferta.ABIERTA) {
            throw new TransicionListaEsperaException("una oferta", estado, intento);
        }
        estado = destino;
    }

    public UUID getId() {
        return id;
    }

    public UUID getSillonId() {
        return sillonId;
    }

    public UUID getTurnoLiberadoId() {
        return turnoLiberadoId;
    }

    public UUID getPrestacionId() {
        return prestacionId;
    }

    public Instant getInicio() {
        return inicio;
    }

    public Instant getFin() {
        return fin;
    }

    public EstadoOferta getEstado() {
        return estado;
    }

    public UUID getTurnoAsignadoId() {
        return turnoAsignadoId;
    }

    public Instant getExpiraAt() {
        return expiraAt;
    }
}
