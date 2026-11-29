package ar.turnos.consultorio;

import java.time.Instant;
import java.time.LocalTime;
import java.util.UUID;

import org.hibernate.annotations.UuidGenerator;

import ar.turnos.shared.tenancy.BaseTenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

/** Franja semanal de atención en la hora local del consultorio (día ISO 1 = lunes). */
@Entity
@Table(name = "horario_atencion")
public class HorarioAtencion extends BaseTenantEntity {

    @Id
    @UuidGenerator
    private UUID id;

    @Column(name = "dia_semana", nullable = false)
    private short diaSemana;

    @Column(name = "hora_inicio", nullable = false)
    private LocalTime horaInicio;

    @Column(name = "hora_fin", nullable = false)
    private LocalTime horaFin;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected HorarioAtencion() {
    }

    public HorarioAtencion(int diaSemana, LocalTime horaInicio, LocalTime horaFin) {
        this.diaSemana = (short) diaSemana;
        this.horaInicio = horaInicio;
        this.horaFin = horaFin;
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

    public int getDiaSemana() {
        return diaSemana;
    }

    public LocalTime getHoraInicio() {
        return horaInicio;
    }

    public LocalTime getHoraFin() {
        return horaFin;
    }
}
