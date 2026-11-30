package ar.turnos.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import ar.turnos.shared.AbstractIntegrationTest;

/** V10 (design D7, D10): estado DESCARTADA y vínculo notificacion → turno protegido por consultorio. */
class RecordatoriosSchemaIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    JdbcTemplate jdbc;

    private UUID consultorio;
    private UUID turno;

    @BeforeEach
    void datos() {
        consultorio = consultorio();
        UUID sillon = UUID.randomUUID();
        jdbc.update("insert into sillon (id, consultorio_id) values (?, ?)", sillon, consultorio);
        UUID prestacion = UUID.randomUUID();
        jdbc.update("insert into prestacion (id, consultorio_id, nombre, duracion_min) values (?, ?, 'Consulta', 30)",
                prestacion, consultorio);
        UUID paciente = UUID.randomUUID();
        jdbc.update("insert into paciente (id, consultorio_id, dni, nombre, apellido, email, telefono) values (?, ?, '33333333', 'Paciente', 'Ficticio', 'paciente@example.com', '+54 11 0000-0001')",
                paciente, consultorio);
        turno = UUID.randomUUID();
        jdbc.update("insert into turno (id, consultorio_id, sillon_id, paciente_id, prestacion_id, inicio, fin, estado, origen) "
                + "values (?, ?, ?, ?, ?, '2026-12-01T13:00:00Z', '2026-12-01T13:30:00Z', 'RESERVADO', 'CONSULTORIO')",
                turno, consultorio, sillon, paciente, prestacion);
    }

    private UUID consultorio() {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into consultorio (id, nombre, slug, email_contacto, estado) values (?, 'Consultorio de prueba', ?, 'contacto@example.com', 'ACTIVO')",
                id, "v10-" + id.toString().substring(0, 8));
        return id;
    }

    private void insertar(UUID consultorioId, UUID turnoId, String estado, String enviadaAt) {
        jdbc.update("insert into notificacion (id, consultorio_id, turno_id, tipo, prioridad, destinatario, payload, estado, programada_para, enviada_at) "
                + "values (?, ?, ?, 'RECORDATORIO', 3, 'p@example.test', '{}'::jsonb, ?, now(), " + enviadaAt + ")",
                UUID.randomUUID(), consultorioId, turnoId, estado);
    }

    @Test
    void v10QuedaAplicada() {
        assertThat(jdbc.queryForObject("select success from flyway_schema_history where version = '10'", Boolean.class))
                .isTrue();
    }

    @Test
    void descartadaSeAceptaYUnEstadoDesconocidoSeRechaza() {
        insertar(consultorio, turno, "DESCARTADA", "null");
        assertThatThrownBy(() -> insertar(consultorio, turno, "EN_PROCESO", "null"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void descartadaConFechaDeEnvioSeRechaza() {
        assertThatThrownBy(() -> insertar(consultorio, turno, "DESCARTADA", "now()"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void turnoDeOtroConsultorioSeRechazaPorLaFkCompuesta() {
        UUID otro = consultorio();
        assertThatThrownBy(() -> insertar(otro, turno, "PENDIENTE", "null"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void turnoNuloSeAcepta() {
        insertar(consultorio, null, "PENDIENTE", "null");
    }
}
