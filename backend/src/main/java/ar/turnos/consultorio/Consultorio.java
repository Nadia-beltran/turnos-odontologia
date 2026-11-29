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
 * Mapea las columnas de V2; las de reglas de reserva las suma V6 (C-08).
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

    @Column(name = "anticipacion_minima_reserva_min", nullable = false)
    private int anticipacionMinimaReservaMin = 60;

    @Column(name = "horizonte_reserva_dias", nullable = false)
    private int horizonteReservaDias = 60;

    @Column(name = "horas_recordatorio", nullable = false)
    private int horasRecordatorio = 48;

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

    public String getTelefono() {
        return telefono;
    }

    public String getDireccion() {
        return direccion;
    }

    public int getAnticipacionMinimaReservaMin() {
        return anticipacionMinimaReservaMin;
    }

    public int getHorizonteReservaDias() {
        return horizonteReservaDias;
    }

    public int getHorasRecordatorio() {
        return horasRecordatorio;
    }

    public void actualizarDatos(String nombre, String slug, String emailContacto, String telefono, String direccion) {
        this.nombre = nombre;
        this.slug = slug;
        this.emailContacto = emailContacto;
        this.telefono = telefono;
        this.direccion = direccion;
    }

    public void actualizarReglas(int anticipacionMinimaReservaMin, int horizonteReservaDias, int horasRecordatorio) {
        this.anticipacionMinimaReservaMin = anticipacionMinimaReservaMin;
        this.horizonteReservaDias = horizonteReservaDias;
        this.horasRecordatorio = horasRecordatorio;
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

    public void cambiarPlan(PlanConsultorio plan) {
        this.plan = plan;
    }

    /** Solo un consultorio {@code ACTIVO} se suspende (C-23 D2). */
    public void suspender() {
        transicionar(EstadoConsultorio.ACTIVO, EstadoConsultorio.SUSPENDIDO);
    }

    /** Solo un consultorio {@code SUSPENDIDO} se reactiva; activar uno sin verificar saltearía RN-AU-02. */
    public void reactivar() {
        transicionar(EstadoConsultorio.SUSPENDIDO, EstadoConsultorio.ACTIVO);
    }

    private void transicionar(EstadoConsultorio desde, EstadoConsultorio hasta) {
        if (estado != desde) {
            throw new TransicionConsultorioInvalidaException(estado, hasta);
        }
        this.estado = hasta;
    }
}
