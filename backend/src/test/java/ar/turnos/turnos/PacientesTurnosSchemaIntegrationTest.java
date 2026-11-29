package ar.turnos.turnos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.SQLException;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import ar.turnos.shared.AbstractIntegrationTest;

/** Spec V7 (design D1): las restricciones protegen aunque falle el servicio. */
class PacientesTurnosSchemaIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    JdbcTemplate jdbc;

    private UUID consultorio;
    private UUID sillon;
    private UUID prestacion;
    private UUID paciente;

    @BeforeEach
    void datos() {
        consultorio = UUID.randomUUID();
        jdbc.update("insert into consultorio (id, nombre, slug, email_contacto, estado) values (?, 'Consultorio de prueba', ?, 'contacto@example.com', 'ACTIVO')",
                consultorio, "v7-" + consultorio.toString().substring(0, 8));
        sillon = UUID.randomUUID();
        jdbc.update("insert into sillon (id, consultorio_id) values (?, ?)", sillon, consultorio);
        prestacion = UUID.randomUUID();
        jdbc.update("insert into prestacion (id, consultorio_id, nombre, duracion_min) values (?, ?, 'Consulta', 30)",
                prestacion, consultorio);
        paciente = paciente(consultorio, "22222222");
    }

    private UUID paciente(UUID c, String dni) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into paciente (id, consultorio_id, dni, nombre, apellido, email, telefono) values (?, ?, ?, 'Paciente', 'Ficticio', 'paciente@example.com', '+54 11 0000-0001')",
                id, c, dni);
        return id;
    }

    private UUID turno(String inicio, String fin, String estado, boolean sobreturno) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into turno (id, consultorio_id, sillon_id, paciente_id, prestacion_id, inicio, fin, estado, origen, es_sobreturno) "
                + "values (?, ?, ?, ?, ?, ?::timestamptz, ?::timestamptz, ?, 'CONSULTORIO', ?)",
                id, consultorio, sillon, paciente, prestacion, inicio, fin, estado, sobreturno);
        return id;
    }

    private void token(UUID turno, String hash) {
        jdbc.update("insert into token_gestion (id, consultorio_id, turno_id, token_hash, expira_at) values (?, ?, ?, ?, now())",
                UUID.randomUUID(), consultorio, turno, hash);
    }

    @Test
    void v7QuedaAplicada() {
        assertThat(jdbc.queryForObject("select success from flyway_schema_history where version = '7'", Boolean.class)).isTrue();
    }

    @Test
    void dniConPuntosLoRechazaLaBase() {
        assertThatThrownBy(() -> paciente(consultorio, "11.111.111")).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void dniUnicoPorConsultorio() {
        assertThatThrownBy(() -> paciente(consultorio, "22222222")).isInstanceOf(DataIntegrityViolationException.class);
        UUID otro = UUID.randomUUID();
        jdbc.update("insert into consultorio (id, nombre, slug, email_contacto, estado) values (?, 'Consultorio de prueba', ?, 'contacto@example.com', 'ACTIVO')",
                otro, "v7-" + otro.toString().substring(0, 8));
        paciente(otro, "22222222");
    }

    @Test
    void turnoVacioSeRechaza() {
        assertThatThrownBy(() -> turno("2026-12-01T13:00:00Z", "2026-12-01T13:00:00Z", "RESERVADO", false))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void turnosActivosSuperpuestosSeRechazanConSqlState23P01() {
        turno("2026-12-01T13:00:00Z", "2026-12-01T13:30:00Z", "RESERVADO", false);
        assertThatThrownBy(() -> turno("2026-12-01T13:15:00Z", "2026-12-01T13:45:00Z", "CONFIRMADO", false))
                .isInstanceOf(DataIntegrityViolationException.class)
                .rootCause().isInstanceOfSatisfying(SQLException.class, e -> assertThat(e.getSQLState()).isEqualTo("23P01"));
    }

    @Test
    void sobreturnoSuperpuestoSeAcepta() {
        turno("2026-12-01T13:00:00Z", "2026-12-01T13:30:00Z", "RESERVADO", false);
        turno("2026-12-01T13:15:00Z", "2026-12-01T13:45:00Z", "RESERVADO", true);
    }

    @Test
    void segundoTokenSinRevocarSeRechazaYTrasRevocarSeAcepta() {
        UUID t = turno("2026-12-01T13:00:00Z", "2026-12-01T13:30:00Z", "RESERVADO", false);
        token(t, "a".repeat(64));
        assertThatThrownBy(() -> token(t, "b".repeat(64))).isInstanceOf(DataIntegrityViolationException.class);
        jdbc.update("update token_gestion set revocado_at = now() where turno_id = ?", t);
        token(t, "b".repeat(64));
    }
}
