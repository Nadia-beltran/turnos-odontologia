package ar.turnos.consultorio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import ar.turnos.shared.AbstractIntegrationTest;

/** Spec V6 (design D1): tablas de configuración y CHECKs que protegen aunque falle el servicio. */
class ConfiguracionSchemaIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    JdbcTemplate jdbc;

    private UUID a;
    private UUID b;

    @BeforeEach
    void consultorios() {
        a = consultorio();
        b = consultorio();
    }

    private UUID consultorio() {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into consultorio (id, nombre, slug, email_contacto, estado) values (?, 'Consultorio de prueba', ?, 'contacto@example.com', 'ACTIVO')",
                id, "schema-" + id.toString().substring(0, 8));
        return id;
    }

    private void prestacion(UUID consultorio, String nombre, int duracion) {
        jdbc.update("insert into prestacion (id, consultorio_id, nombre, duracion_min) values (?, ?, ?, ?)",
                UUID.randomUUID(), consultorio, nombre, duracion);
    }

    private void horario(UUID consultorio, int dia, String inicio, String fin) {
        jdbc.update("insert into horario_atencion (id, consultorio_id, dia_semana, hora_inicio, hora_fin) values (?, ?, ?, ?::time, ?::time)",
                UUID.randomUUID(), consultorio, dia, inicio, fin);
    }

    private void bloqueo(UUID consultorio, String inicio, String fin, String tipo) {
        jdbc.update("insert into bloqueo (id, consultorio_id, inicio, fin, tipo) values (?, ?, ?::timestamptz, ?::timestamptz, ?)",
                UUID.randomUUID(), consultorio, inicio, fin, tipo);
    }

    @Test
    void lasTresTablasYLasReglasConSusDefaults() {
        assertThat(jdbc.queryForList("select table_name from information_schema.tables where table_schema = 'public' "
                + "and table_name in ('prestacion','horario_atencion','bloqueo')", String.class)).hasSize(3);
        assertThat(jdbc.queryForMap("select anticipacion_minima_reserva_min a, horizonte_reserva_dias h, horas_recordatorio r "
                + "from consultorio where id = ?", a))
                .containsEntry("a", 60).containsEntry("h", 60).containsEntry("r", 48);
    }

    @Test
    void prestacionRechazaDuracionesInvalidas() {
        prestacion(a, "Mínima", 5);
        prestacion(a, "Máxima", 480);
        assertThatThrownBy(() -> prestacion(a, "No múltiplo", 32)).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> prestacion(a, "Excedida", 485)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void nombreDePrestacionUnicoPorConsultorio() {
        prestacion(a, "Blanqueamiento", 90);
        assertThatThrownBy(() -> prestacion(a, "Blanqueamiento", 60)).isInstanceOf(DataIntegrityViolationException.class);
        prestacion(b, "Blanqueamiento", 90); // otro consultorio: permitido
    }

    @Test
    void horarioRechazaDiaYRangoInvalidos() {
        horario(a, 7, "09:00", "10:00");
        assertThatThrownBy(() -> horario(a, 8, "09:00", "10:00")).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> horario(a, 0, "09:00", "10:00")).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> horario(a, 1, "18:00", "09:00")).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> horario(a, 1, "09:00", "09:00")).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void bloqueoRechazaRangoYTipoInvalidos() {
        bloqueo(a, "2026-12-25T03:00Z", "2026-12-26T03:00Z", "FERIADO");
        assertThatThrownBy(() -> bloqueo(a, "2026-12-25T03:00Z", "2026-12-25T03:00Z", "OTRO"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> bloqueo(a, "2026-12-26T03:00Z", "2026-12-25T03:00Z", "OTRO"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> bloqueo(a, "2026-12-25T03:00Z", "2026-12-26T03:00Z", "LICENCIA"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void reglasDelConsultorioAcotadas() {
        for (String sql : List.of(
                "update consultorio set horas_recordatorio = 24 where id = ?",
                "update consultorio set horas_recordatorio = 169 where id = ?",
                "update consultorio set horizonte_reserva_dias = 0 where id = ?",
                "update consultorio set horizonte_reserva_dias = 366 where id = ?",
                "update consultorio set anticipacion_minima_reserva_min = -1 where id = ?",
                "update consultorio set anticipacion_minima_reserva_min = 10081 where id = ?")) {
            assertThatThrownBy(() -> jdbc.update(sql, a)).as(sql).isInstanceOf(DataIntegrityViolationException.class);
        }
        // límites inclusivos
        jdbc.update("update consultorio set horas_recordatorio = 25, horizonte_reserva_dias = 1, anticipacion_minima_reserva_min = 0 where id = ?", a);
        jdbc.update("update consultorio set horas_recordatorio = 168, horizonte_reserva_dias = 365, anticipacion_minima_reserva_min = 10080 where id = ?", a);
    }
}
