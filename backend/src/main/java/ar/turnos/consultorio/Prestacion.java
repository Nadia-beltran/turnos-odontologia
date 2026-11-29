package ar.turnos.consultorio;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.UuidGenerator;

import ar.turnos.shared.tenancy.BaseTenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

/** Prestación del catálogo del consultorio. Se da de baja con {@code activa = false}, no se borra (design D4). */
@Entity
@Table(name = "prestacion")
public class Prestacion extends BaseTenantEntity {

    @Id
    @UuidGenerator
    private UUID id;

    @Column(nullable = false, length = 80)
    private String nombre;

    @Column(name = "duracion_min", nullable = false)
    private int duracionMin;

    @Column(name = "reservable_online", nullable = false)
    private boolean reservableOnline;

    @Column(nullable = false)
    private boolean activa = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Prestacion() {
    }

    public Prestacion(String nombre, int duracionMin, boolean reservableOnline) {
        this.nombre = nombre;
        this.duracionMin = duracionMin;
        this.reservableOnline = reservableOnline;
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

    public String getNombre() {
        return nombre;
    }

    public int getDuracionMin() {
        return duracionMin;
    }

    public boolean isReservableOnline() {
        return reservableOnline;
    }

    public boolean isActiva() {
        return activa;
    }

    public void actualizar(String nombre, int duracionMin, boolean reservableOnline, boolean activa) {
        this.nombre = nombre;
        this.duracionMin = duracionMin;
        this.reservableOnline = reservableOnline;
        this.activa = activa;
    }

    public void desactivar() {
        this.activa = false;
    }
}
