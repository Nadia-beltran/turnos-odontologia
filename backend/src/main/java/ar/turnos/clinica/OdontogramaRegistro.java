package ar.turnos.clinica;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.UuidGenerator;

import ar.turnos.shared.tenancy.BaseTenantEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Registro del odontograma: append-only (RN-CL-01, design D6). Sin setters, sin {@code @Version}; una corrección es un
 * registro nuevo que apunta al anterior con {@code reemplazaId}. Relaciones como ids (no {@code @ManyToOne}).
 */
@Entity
@Immutable
@Table(name = "odontograma_registro")
public class OdontogramaRegistro extends BaseTenantEntity {

    @Id
    @UuidGenerator
    private UUID id;

    @Column(name = "paciente_id", nullable = false, updatable = false)
    private UUID pacienteId;

    @Column(nullable = false, updatable = false)
    private short pieza;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 20)
    private CaraDental cara;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 25)
    private EstadoPieza estado;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 15)
    private SituacionPieza situacion;

    @Column(updatable = false, length = 500)
    private String nota;

    @Column(name = "registrado_por", nullable = false, updatable = false)
    private UUID registradoPor;

    @Column(name = "registrado_at", nullable = false, updatable = false)
    private Instant registradoAt;

    @Column(name = "reemplaza_id", updatable = false)
    private UUID reemplazaId;

    protected OdontogramaRegistro() {
    }

    public OdontogramaRegistro(UUID pacienteId, PiezaFdi pieza, CaraDental cara, EstadoPieza estado,
            SituacionPieza situacion, String nota, UUID registradoPor, Instant registradoAt, UUID reemplazaId) {
        this.pacienteId = pacienteId;
        this.pieza = (short) pieza.codigo();
        this.cara = cara;
        this.estado = estado;
        this.situacion = situacion;
        this.nota = nota;
        this.registradoPor = registradoPor;
        this.registradoAt = registradoAt;
        this.reemplazaId = reemplazaId;
    }

    public UUID getId() {
        return id;
    }

    public UUID getPacienteId() {
        return pacienteId;
    }

    public int getPieza() {
        return pieza;
    }

    public CaraDental getCara() {
        return cara;
    }

    public EstadoPieza getEstado() {
        return estado;
    }

    public SituacionPieza getSituacion() {
        return situacion;
    }

    public String getNota() {
        return nota;
    }

    public UUID getRegistradoPor() {
        return registradoPor;
    }

    public Instant getRegistradoAt() {
        return registradoAt;
    }

    public UUID getReemplazaId() {
        return reemplazaId;
    }
}
