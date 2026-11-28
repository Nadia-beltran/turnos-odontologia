package ar.turnos.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;

import ar.turnos.shared.AbstractIntegrationTest;

/** Spec account-registration "Administrador SaaS inicial" (design D11). */
@TestPropertySource(properties = { "app.admin.email= Admin.Ficticio@Example.com ", "app.admin.password=clave-admin-ficticia" })
class AdminSeedIntegrationTest extends AbstractIntegrationTest {

    private static final String EMAIL = "admin.ficticio@example.com";

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PasswordEncoder encoder;

    private int cuantos() {
        return jdbc.queryForObject("select count(*) from usuario where email = ?", Integer.class, EMAIL);
    }

    @Test
    void alArrancarCreaElAdminVerificadoYSinConsultorio() {
        assertThat(jdbc.queryForMap("select rol, email_verificado, consultorio_id, password_hash from usuario where email = ?",
                EMAIL))
                .containsEntry("rol", "ADMIN_SAAS").containsEntry("email_verificado", true)
                .containsEntry("consultorio_id", null)
                .satisfies(fila -> assertThat(encoder.matches("clave-admin-ficticia", (String) fila.get("password_hash"))).isTrue());
    }

    @Test
    void unSegundoArranqueNoLoModifica() throws Exception {
        String antes = jdbc.queryForObject("select password_hash from usuario where email = ?", String.class, EMAIL);

        new AdminSeed(jdbc, encoder, EMAIL, "otra-clave-ficticia").run(null);

        assertThat(cuantos()).isEqualTo(1);
        assertThat(jdbc.queryForObject("select password_hash from usuario where email = ?", String.class, EMAIL))
                .isEqualTo(antes);
    }

    @Test
    void conContrasenaCortaFallaNombrandoLaVariableSinMostrarSuValor() {
        assertThatThrownBy(() -> new AdminSeed(jdbc, encoder, "otro.admin@example.com", "corta123").run(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("APP_ADMIN_PASSWORD").hasMessageNotContaining("corta123");
        assertThat(jdbc.queryForObject("select count(*) from usuario where email = 'otro.admin@example.com'", Integer.class))
                .isZero();
    }

    @Test
    void sinVariablesNoHaceNada() {
        int antes = jdbc.queryForObject("select count(*) from usuario where rol = 'ADMIN_SAAS'", Integer.class);

        new AdminSeed(jdbc, encoder, "", "").run(null);

        assertThat(jdbc.queryForObject("select count(*) from usuario where rol = 'ADMIN_SAAS'", Integer.class)).isEqualTo(antes);
    }
}
