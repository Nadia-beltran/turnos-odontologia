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

/** Sillón del consultorio (uno por consultorio en v1, DD-05). Se crea solo en el alta. */
@Entity
@Table(name = "sillon")
public class Sillon extends BaseTenantEntity {

    @Id
    @UuidGenerator
    private UUID id;

    @Column(nullable = false, length = 60)
    private String nombre;

    @Column(nullable = false)
    private boolean activo = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Sillon() {
    }

    public Sillon(String nombre) {
        this.nombre = nombre;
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

    public boolean isActivo() {
        return activo;
    }

    public void renombrar(String nombre) {
        this.nombre = nombre;
    }
}
