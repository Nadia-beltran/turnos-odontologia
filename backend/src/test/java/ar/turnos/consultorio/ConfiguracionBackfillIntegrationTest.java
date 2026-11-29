package ar.turnos.consultorio;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import ar.turnos.shared.TestcontainersConfiguration;

/** V6 (design D1): un consultorio creado antes de la migración termina con prestaciones y horario por defecto. */
@Testcontainers(disabledWithoutDocker = true)
class ConfiguracionBackfillIntegrationTest {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(TestcontainersConfiguration.POSTGRES);

    private Flyway flyway(String target) {
        return Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration")
                .target(target)
                .load();
    }

    @Test
    void consultorioAnteriorAV6QuedaConConfiguracionInicial() {
        flyway("5.1").migrate();
        JdbcTemplate jdbc = new JdbcTemplate(new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(),
                POSTGRES.getPassword()));
        UUID viejo = UUID.randomUUID();
        UUID otro = UUID.randomUUID();
        for (UUID id : new UUID[] { viejo, otro }) {
            jdbc.update("insert into consultorio (id, nombre, slug, email_contacto, estado) values (?, 'Consultorio previo', ?, 'contacto@example.com', 'ACTIVO')",
                    id, "previo-" + id.toString().substring(0, 8));
        }

        flyway("latest").migrate();

        for (UUID id : new UUID[] { viejo, otro }) {
            assertThat(jdbc.queryForList("select nombre || ':' || duracion_min from prestacion where consultorio_id = ? order by nombre",
                    String.class, id))
                    .containsExactly("Arreglo/obturación:45", "Consulta:30", "Control:20", "Extracción:60", "Limpieza:45");
            assertThat(jdbc.queryForList("select dia_semana || ' ' || hora_inicio || '-' || hora_fin from horario_atencion "
                    + "where consultorio_id = ? order by dia_semana", String.class, id))
                    .containsExactly("1 09:00:00-18:00:00", "2 09:00:00-18:00:00", "3 09:00:00-18:00:00",
                            "4 09:00:00-18:00:00", "5 09:00:00-18:00:00");
            assertThat(jdbc.queryForObject("select count(*) from prestacion where consultorio_id = ? and activa and reservable_online",
                    Integer.class, id)).isEqualTo(5);
        }
    }
}
