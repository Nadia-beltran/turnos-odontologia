package ar.turnos.auth;

import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

/** Carga el usuario por email para {@code DaoAuthenticationProvider}; vive en la transacción del login. */
@Service
class CuentaUserDetailsService implements UserDetailsService {

    private final CuentaPorEmail cuentas;

    CuentaUserDetailsService(CuentaPorEmail cuentas) {
        this.cuentas = cuentas;
    }

    @Override
    public UserDetails loadUserByUsername(String email) {
        return cuentas.conUsuario(email, usuario -> usuario
                .map(u -> User.withUsername(u.getEmail()).password(u.getPasswordHash()).roles(u.getRol().name())
                        .disabled(!u.isActivo()).build())
                .orElseThrow(() -> new UsernameNotFoundException("Usuario inexistente")));
    }
}
