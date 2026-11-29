package ar.turnos.listaespera;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

import ar.turnos.shared.tenancy.BaseTenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

/** Inscripción de un paciente en la lista de espera. El estado solo cambia con los métodos de transición (design D1). */
@Entity
@Table(name = "inscripcion_espera")
public class InscripcionEspera extends BaseTenantEntity {

    @Id
    @UuidGenerator
    private UUID id;

    @Column(name = "paciente_id", nullable = false, updatable = false)
    private UUID pacienteId;

    @Column(name = "prestacion_id", updatable = false)
    private UUID prestacionId;

    @Column(name = "fecha_desde", nullable = false, updatable = false)
    private LocalDate fechaDesde;

    @Column(name = "fecha_hasta", nullable = false, updatable = false)
    private LocalDate fechaHasta;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoInscripcion estado = EstadoInscripcion.ACTIVA;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "token_baja_hash", nullable = false, updatable = false, length = 64)
    private String tokenBajaHash;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected InscripcionEspera() {
    }

    public InscripcionEspera(UUID pacienteId, UUID prestacionId, LocalDate fechaDesde, LocalDate fechaHasta, String tokenBajaHash) {
        this.pacienteId = pacienteId;
        this.prestacionId = prestacionId;
        this.fechaDesde = fechaDesde;
        this.fechaHasta = fechaHasta;
        this.tokenBajaHash = tokenBajaHash;
    }

    @PrePersist
    void alCrear() {
        createdAt = updatedAt = Instant.now();
    }

    @PreUpdate
    void alModificar() {
        updatedAt = Instant.now();
    }

    /** ACTIVA → ASIGNADA (RN-LE-04). */
    public void asignar() {
        pasarA(EstadoInscripcion.ASIGNADA, "asignar");
    }

    /** ACTIVA → CANCELADA. */
    public void cancelar() {
        pasarA(EstadoInscripcion.CANCELADA, "cancelar");
    }

    /** ACTIVA → VENCIDA (RN-LE-07). */
    public void vencer() {
        pasarA(EstadoInscripcion.VENCIDA, "vencer");
    }

    private void pasarA(EstadoInscripcion destino, String intento) {
        if (estado != EstadoInscripcion.ACTIVA) {
            throw new TransicionListaEsperaException("una inscripción", estado, intento);
        }
        estado = destino;
    }

    public UUID getId() {
        return id;
    }

    public UUID getPacienteId() {
        return pacienteId;
    }

    public UUID getPrestacionId() {
        return prestacionId;
    }

    public LocalDate getFechaDesde() {
        return fechaDesde;
    }

    public LocalDate getFechaHasta() {
        return fechaHasta;
    }

    public EstadoInscripcion getEstado() {
        return estado;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
