package ar.turnos.turnos;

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

/**
 * Turno de un sillón. El estado solo cambia con los métodos de transición, que aplican RN-TU-01 (design D3).
 * Las relaciones son ids, no {@code @ManyToOne}, para no acoplar el mapeo a entidades de otros módulos (design D2).
 */
@Entity
@Table(name = "turno")
public class Turno extends BaseTenantEntity {

    @Id
    @UuidGenerator
    private UUID id;

    @Column(name = "sillon_id", nullable = false, updatable = false)
    private UUID sillonId;

    @Column(name = "paciente_id", nullable = false, updatable = false)
    private UUID pacienteId;

    @Column(name = "prestacion_id", nullable = false, updatable = false)
    private UUID prestacionId;

    @Column(nullable = false, updatable = false)
    private Instant inicio;

    @Column(nullable = false, updatable = false)
    private Instant fin;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TurnoEstado estado = TurnoEstado.RESERVADO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 20)
    private OrigenTurno origen;

    @Column(name = "es_sobreturno", nullable = false, updatable = false)
    private boolean esSobreturno;

    @Column(name = "turno_origen_id", updatable = false)
    private UUID turnoOrigenId;

    @Enumerated(EnumType.STRING)
    @Column(name = "cancelado_por", length = 20)
    private CanceladoPor canceladoPor;

    @Column(name = "cancelado_at")
    private Instant canceladoAt;

    @Column(name = "recordatorio_enviado_at")
    private Instant recordatorioEnviadoAt;

    @Version
    private int version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Turno() {
    }

    public Turno(UUID sillonId, UUID pacienteId, UUID prestacionId, Instant inicio, Instant fin, OrigenTurno origen,
            boolean esSobreturno, UUID turnoOrigenId) {
        this.sillonId = sillonId;
        this.pacienteId = pacienteId;
        this.prestacionId = prestacionId;
        this.inicio = inicio;
        this.fin = fin;
        this.origen = origen;
        this.esSobreturno = esSobreturno;
        this.turnoOrigenId = turnoOrigenId;
    }

    @PrePersist
    void alCrear() {
        createdAt = updatedAt = Instant.now();
    }

    @PreUpdate
    void alModificar() {
        updatedAt = Instant.now();
    }

    /** @return {@code false} si ya estaba confirmado (idempotente, RN-EX-01); no cambia nada */
    public boolean confirmar() {
        if (estado == TurnoEstado.CONFIRMADO) {
            return false;
        }
        pasarA(TurnoEstado.CONFIRMADO, "confirmar");
        return true;
    }

    public void cancelar(CanceladoPor quien, Instant ahora) {
        pasarA(TurnoEstado.CANCELADO, "cancelar");
        canceladoPor = quien;
        canceladoAt = ahora;
    }

    public void marcarReprogramado() {
        pasarA(TurnoEstado.REPROGRAMADO, "reprogramar");
    }

    /** Primer registro de asistencia (RN-TU-01): solo desde el instante de inicio. */
    public void registrarAsistencia(TurnoEstado destino, Instant ahora) {
        if (destino != TurnoEstado.ATENDIDO && destino != TurnoEstado.AUSENTE) {
            throw new IllegalArgumentException("La asistencia es ATENDIDO o AUSENTE");
        }
        if (estado != TurnoEstado.RESERVADO && estado != TurnoEstado.CONFIRMADO) {
            throw new TransicionInvalidaException(estado, "registrar asistencia");
        }
        if (ahora.isBefore(inicio)) {
            throw new TransicionInvalidaException(estado, "registrar asistencia antes del inicio");
        }
        pasarA(destino, "registrar asistencia");
    }

    /** Corrección entre ATENDIDO y AUSENTE. */
    public void corregirAsistencia(TurnoEstado destino) {
        if (estado != TurnoEstado.ATENDIDO && estado != TurnoEstado.AUSENTE) {
            throw new TransicionInvalidaException(estado, "corregir asistencia");
        }
        pasarA(destino, "corregir asistencia");
    }

    private void pasarA(TurnoEstado destino, String intento) {
        if (!estado.puedePasarA(destino)) {
            throw new TransicionInvalidaException(estado, intento);
        }
        estado = destino;
    }

    public UUID getId() {
        return id;
    }

    public UUID getSillonId() {
        return sillonId;
    }

    public UUID getPacienteId() {
        return pacienteId;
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

    public TurnoEstado getEstado() {
        return estado;
    }

    public OrigenTurno getOrigen() {
        return origen;
    }

    public boolean isEsSobreturno() {
        return esSobreturno;
    }

    public UUID getTurnoOrigenId() {
        return turnoOrigenId;
    }

    public CanceladoPor getCanceladoPor() {
        return canceladoPor;
    }

    public Instant getCanceladoAt() {
        return canceladoAt;
    }

    public int getVersion() {
        return version;
    }
}
