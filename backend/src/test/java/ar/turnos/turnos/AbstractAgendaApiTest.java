package ar.turnos.turnos;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

import ar.turnos.consultorio.AbstractConfiguracionApiTest;
import ar.turnos.turnos.TurnosTestConfig.RelojDePrueba;

/**
 * Base de los tests HTTP de C-12: consultorios por la API de registro (con la prestación {@code Consulta} del seed) y el
 * reloj fijo en {@link #AHORA}, el 2026-12-01 a las 09:00 de Buenos Aires.
 */
@Import(TurnosTestConfig.class)
abstract class AbstractAgendaApiTest extends AbstractConfiguracionApiTest {

    static final Instant AHORA = Instant.parse("2026-12-01T12:00:00Z");

    @Autowired
    RelojDePrueba reloj;

    @BeforeEach
    void fijarReloj() {
        reloj.fijar(AHORA);
    }

    @AfterEach
    void liberarReloj() {
        reloj.liberar();
    }

    protected UUID paciente(UUID consultorio, String dni, String apellido) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into paciente (id, consultorio_id, dni, nombre, apellido, email, telefono) values (?, ?, ?, 'Paciente', ?, ?, '+54 11 0000-0001')",
                id, consultorio, dni, apellido, "paciente." + dni + "@example.com");
        return id;
    }

    protected UUID consulta(UUID consultorio) {
        return jdbc.queryForObject("select id from prestacion where consultorio_id = ? and nombre = 'Consulta'", UUID.class,
                consultorio);
    }

    /** Turno insertado por SQL (sin token ni email); {@code inicio} en UTC, dura 30 minutos. */
    protected UUID turno(UUID consultorio, UUID paciente, String inicioUtc, String estado, boolean sobreturno) {
        UUID id = UUID.randomUUID();
        Instant inicio = Instant.parse(inicioUtc);
        jdbc.update("insert into turno (id, consultorio_id, sillon_id, paciente_id, prestacion_id, inicio, fin, estado, origen, es_sobreturno) "
                + "values (?, ?, (select id from sillon where consultorio_id = ?), ?, ?, ?, ?, ?, 'CONSULTORIO', ?)",
                id, consultorio, consultorio, paciente, consulta(consultorio), java.sql.Timestamp.from(inicio),
                java.sql.Timestamp.from(inicio.plusSeconds(1800)), estado, sobreturno);
        return id;
    }

    protected String estado(UUID turno) {
        return jdbc.queryForObject("select estado from turno where id = ?", String.class, turno);
    }
}
