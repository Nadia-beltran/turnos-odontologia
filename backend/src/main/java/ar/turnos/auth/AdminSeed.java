package ar.turnos.auth;

import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Crea el {@code ADMIN_SAAS} inicial desde {@code APP_ADMIN_EMAIL} y {@code APP_ADMIN_PASSWORD} (KB 04 §Seed, design D11).
 * Inserta por JDBC con {@code ON CONFLICT DO NOTHING}: no lee datos de negocio, así que no necesita el modo sistema, y
 * nunca modifica un administrador existente.
 */
@Component
class AdminSeed implements ApplicationRunner {

    static final int MIN_PASSWORD = 10;

    private final JdbcTemplate jdbc;
    private final PasswordEncoder encoder;
    private final String email;
    private final String password;

    AdminSeed(JdbcTemplate jdbc, PasswordEncoder encoder, @Value("${app.admin.email:}") String email,
            @Value("${app.admin.password:}") String password) {
        this.jdbc = jdbc;
        this.encoder = encoder;
        this.email = email;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (email.isBlank() && password.isBlank()) {
            return; // perfil dev o tests: sin variables no se crea nada
        }
        if (password.length() < MIN_PASSWORD) {
            // Solo se nombra la variable: el valor nunca se muestra.
            throw new IllegalStateException("APP_ADMIN_PASSWORD debe tener al menos " + MIN_PASSWORD + " caracteres");
        }
        jdbc.update("insert into usuario (id, consultorio_id, email, password_hash, nombre, rol, email_verificado) "
                + "values (?, null, ?, ?, 'Administrador', 'ADMIN_SAAS', true) on conflict (email) do nothing",
                UUID.randomUUID(), CuentaPorEmail.normalizar(email), encoder.encode(password));
    }
}
