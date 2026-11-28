package ar.turnos.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import ar.turnos.shared.AbstractIntegrationTest;

/** Spec schema-migrations aplicada a V5 y V5_1 (C-06, design D3). */
class AuthSchemaIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void v5YV5_1QuedanAplicadas() {
        Integer aplicadas = jdbc.queryForObject(
                "select count(*) from flyway_schema_history where version in ('5', '5.1') and success", Integer.class);
        assertThat(aplicadas).isEqualTo(2);
    }

    @Test
    void existenLasTablasDeSesionYDeTokens() {
        for (String tabla : new String[] { "spring_session", "spring_session_attributes", "token_cuenta" }) {
            assertThat(jdbc.queryForObject("select to_regclass(?) is not null", Boolean.class, tabla))
                    .as(tabla).isTrue();
        }
    }

    @Test
    void usuarioTieneColumnasDeBloqueoConDefaults() {
        UUID consultorio = consultorio();
        UUID usuario = usuario(consultorio);
        assertThat(jdbc.queryForObject("select intentos_fallidos from usuario where id = ?", Integer.class, usuario))
                .isZero();
        assertThat(jdbc.queryForObject("select bloqueado_hasta from usuario where id = ?", Object.class, usuario))
                .isNull();
    }

    @Test
    void tokenHashEsUnico() {
        UUID usuario = usuario(consultorio());
        String hash = "a".repeat(64);
        insertarToken(usuario, "VERIFICACION_EMAIL", hash);
        assertThatThrownBy(() -> insertarToken(usuario, "RECUPERACION_CONTRASENA", hash))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void tipoDeTokenTieneCheck() {
        UUID usuario = usuario(consultorio());
        assertThatThrownBy(() -> insertarToken(usuario, "OTRO", "b".repeat(64)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private void insertarToken(UUID usuario, String tipo, String hash) {
        jdbc.update("insert into token_cuenta (id, usuario_id, tipo, token_hash, expira_at) values (?, ?, ?, ?, now())",
                UUID.randomUUID(), usuario, tipo, hash);
    }

    private UUID consultorio() {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into consultorio (id, nombre, slug, email_contacto, estado) values (?, 'Consultorio de prueba', ?, 'contacto@example.com', 'ACTIVO')",
                id, "schema-" + id.toString().substring(0, 8));
        return id;
    }

    private UUID usuario(UUID consultorio) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into usuario (id, consultorio_id, email, password_hash, nombre, rol) values (?, ?, ?, 'x', 'Ana Ficticia', 'ODONTOLOGO')",
                id, consultorio, id + "@example.com");
        return id;
    }
}
