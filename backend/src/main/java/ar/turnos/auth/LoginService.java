package ar.turnos.auth;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Login con bloqueo por intentos (design D8). El resultado fallido se devuelve en lugar de lanzarse dentro de la
 * transacción: lanzar la revertiría y se perdería el conteo del intento fallido.
 */
@Service
class LoginService {

    private final CuentaPorEmail cuentas;
    private final TransactionTemplate tx;
    private final DaoAuthenticationProvider proveedor;
    private final Clock clock;
    private final int maxIntentos;
    private final Duration bloqueo;

    LoginService(CuentaPorEmail cuentas, CuentaUserDetailsService detalles, PasswordEncoder encoder,
            TransactionTemplate tx, Clock clock, @Value("${app.auth.max-intentos}") int maxIntentos,
            @Value("${app.auth.bloqueo}") Duration bloqueo) {
        this.cuentas = cuentas;
        this.tx = tx;
        this.clock = clock;
        this.maxIntentos = maxIntentos;
        this.bloqueo = bloqueo;
        this.proveedor = new DaoAuthenticationProvider(detalles);
        this.proveedor.setPasswordEncoder(encoder);
    }

    /** @return el usuario autenticado, o {@code null} si las credenciales no valen o la cuenta está bloqueada o inactiva */
    Usuario autenticar(String email, String password) {
        return tx.execute(status -> cuentas.conUsuario(email, opt -> {
            Usuario u = opt.orElse(null);
            Instant ahora = clock.instant();
            if (u == null || !u.isActivo() || u.estaBloqueado(ahora)) {
                return null;
            }
            try {
                proveedor.authenticate(new UsernamePasswordAuthenticationToken(u.getEmail(), password));
            } catch (AuthenticationException e) {
                u.registrarFallo(maxIntentos, ahora.plus(bloqueo));
                return null;
            }
            u.registrarLoginExitoso(ahora);
            return u;
        }));
    }
}
