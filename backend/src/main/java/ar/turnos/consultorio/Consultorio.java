package ar.turnos.consultorio;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.UuidGenerator;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

/**
 * Consultorio (el tenant). No lleva filtro de tenant ni {@code consultorio_id}: es la raíz (C-04 D2, C-06 D1).
 * Mapea las columnas de V2; las de reglas de reserva las suma C-08 con V6.
 */
@Entity
@Table(name = "consultorio")
public class Consultorio {

    @Id
    @UuidGenerator
    private UUID id;

    @Column(nullable = false, length = 120)
    private String nombre;

    @Column(nullable = false, length = 60, unique = true)
    private String slug;

    @Column(name = "email_contacto", nullable = false, length = 254)
    private String emailContacto;

    @Column(length = 30)
    private String telefono;

    @Column(length = 200)
    private String direccion;

    @Column(name = "zona_horaria", nullable = false, length = 50)
    private String zonaHoraria = "America/Argentina/Buenos_Aires";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PlanConsultorio plan = PlanConsultorio.GRATUITO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private EstadoConsultorio estado;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Consultorio() {
    }

    public Consultorio(String nombre, String slug, String emailContacto, EstadoConsultorio estado) {
        this.nombre = nombre;
        this.slug = slug;
        this.emailContacto = emailContacto;
        this.estado = estado;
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

    public String getSlug() {
        return slug;
    }

    public String getEmailContacto() {
        return emailContacto;
    }

    public String getZonaHoraria() {
        return zonaHoraria;
    }

    public PlanConsultorio getPlan() {
        return plan;
    }

    public EstadoConsultorio getEstado() {
        return estado;
    }

    public void activar() {
        this.estado = EstadoConsultorio.ACTIVO;
    }
}
