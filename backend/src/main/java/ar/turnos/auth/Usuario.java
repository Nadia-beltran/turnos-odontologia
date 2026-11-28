package ar.turnos.auth;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.Filter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

import ar.turnos.shared.tenancy.TenantContext;
import ar.turnos.shared.tenancy.TenantViolationException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreRemove;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

/**
 * Usuario del panel. Su {@code consultorio_id} es nullable (el {@code ADMIN_SAAS} no tiene), así que no extiende
 * {@code BaseTenantEntity}: declara el filtro y sus propias guardas, como {@code Notificacion} (C-06 D1).
 */
@Entity
@Table(name = "usuario")
@Filter(name = "tenant")
public class Usuario {

    @Id
    @UuidGenerator
    private UUID id;

    @Column(name = "consultorio_id", updatable = false)
    private UUID consultorioId;

    @Column(nullable = false, length = 254, unique = true)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Column(nullable = false, length = 120)
    private String nombre;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private Rol rol;

    @Column(name = "email_verificado", nullable = false)
    private boolean emailVerificado;

    @Column(nullable = false)
    private boolean activo = true;

    @Column(name = "ultimo_login_at")
    private Instant ultimoLoginAt;

    @JdbcTypeCode(SqlTypes.SMALLINT)
    @Column(name = "intentos_fallidos", nullable = false)
    private int intentosFallidos;

    @Column(name = "bloqueado_hasta")
    private Instant bloqueadoHasta;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Usuario() {
    }

    public Usuario(UUID consultorioId, String email, String passwordHash, String nombre, Rol rol) {
        this.consultorioId = consultorioId;
        this.email = email;
        this.passwordHash = passwordHash;
        this.nombre = nombre;
        this.rol = rol;
    }

    @PrePersist
    void alCrear() {
        if (consultorioId == null) {
            if (rol != Rol.ADMIN_SAAS) {
                throw new TenantViolationException("Solo el ADMIN_SAAS puede no tener consultorio");
            }
        } else if (!TenantContext.esModoSistema() && !consultorioId.equals(TenantContext.requerido())) {
            throw new TenantViolationException("No se puede crear un dato de otro consultorio");
        }
        createdAt = updatedAt = Instant.now();
    }

    @PreUpdate
    void alModificar() {
        // Un ADMIN_SAAS (sin consultorio) solo se modifica en modo sistema.
        if (!TenantContext.esModoSistema() && !TenantContext.requerido().equals(consultorioId)) {
            throw new TenantViolationException("No se puede modificar un dato de otro consultorio");
        }
        updatedAt = Instant.now();
    }

    @PreRemove
    void alBorrar() {
        throw new TenantViolationException("Los usuarios no se borran: se desactivan");
    }

    public UUID getId() {
        return id;
    }

    public UUID getConsultorioId() {
        return consultorioId;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getNombre() {
        return nombre;
    }

    public Rol getRol() {
        return rol;
    }

    public boolean isEmailVerificado() {
        return emailVerificado;
    }

    public boolean isActivo() {
        return activo;
    }

    public Instant getUltimoLoginAt() {
        return ultimoLoginAt;
    }

    public int getIntentosFallidos() {
        return intentosFallidos;
    }

    public Instant getBloqueadoHasta() {
        return bloqueadoHasta;
    }

    public boolean estaBloqueado(Instant ahora) {
        return bloqueadoHasta != null && bloqueadoHasta.isAfter(ahora);
    }

    public void verificarEmail() {
        this.emailVerificado = true;
    }

    public void cambiarPassword(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public void desactivar() {
        this.activo = false;
    }

    /** Suma un fallo; al llegar a {@code maxIntentos} bloquea hasta {@code bloqueadoHasta} y reinicia el contador (D8). */
    public void registrarFallo(int maxIntentos, Instant nuevoBloqueoHasta) {
        intentosFallidos++;
        if (intentosFallidos >= maxIntentos) {
            bloqueadoHasta = nuevoBloqueoHasta;
            intentosFallidos = 0;
        }
    }

    public void registrarLoginExitoso(Instant ahora) {
        intentosFallidos = 0;
        bloqueadoHasta = null;
        ultimoLoginAt = ahora;
    }
}
