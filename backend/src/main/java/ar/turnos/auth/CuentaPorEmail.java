package ar.turnos.auth;

import java.util.Locale;
import java.util.Optional;
import java.util.function.Function;

import org.springframework.stereotype.Component;

import ar.turnos.shared.tenancy.TenantContext;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/**
 * ÚNICO punto de C-06 que usa el modo sistema de {@code TenantContext} (design D2): buscar un usuario por email cuando
 * todavía no se conoce su consultorio. Lo comparten el login y el pedido de recuperación.
 *
 * <p>Debe llamarse dentro de una transacción de quien llama: el callback corre dentro del bloque de modo sistema y con la
 * entidad administrada, y se hace {@code flush} antes de salir para que las guardas de {@code Usuario} se evalúen en modo
 * sistema y no después, cuando ya no lo está.
 */
@Component
class CuentaPorEmail {

    private final UsuarioRepository usuarios;

    @PersistenceContext
    private EntityManager em;

    CuentaPorEmail(UsuarioRepository usuarios) {
        this.usuarios = usuarios;
    }

    static String normalizar(String email) {
        return email == null ? null : email.strip().toLowerCase(Locale.ROOT);
    }

    <T> T conUsuario(String email, Function<Optional<Usuario>, T> accion) {
        return TenantContext.comoSistema(() -> {
            T resultado = accion.apply(usuarios.findByEmail(normalizar(email)));
            em.flush();
            return resultado;
        });
    }
}
