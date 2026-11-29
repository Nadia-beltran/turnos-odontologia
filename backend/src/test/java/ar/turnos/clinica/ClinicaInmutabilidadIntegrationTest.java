package ar.turnos.clinica;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

import ar.turnos.shared.AbstractIntegrationTest;

/** RN-CL-01: la base aborta UPDATE y DELETE de la ficha, por SQL directo y no por el ORM (design D2). */
class ClinicaInmutabilidadIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    JdbcTemplate jdbc;

    private UUID registro;
    private UUID evolucion;

    @BeforeEach
    void datos() {
        UUID consultorio = UUID.randomUUID();
        jdbc.update("insert into consultorio (id, nombre, slug, email_contacto, estado) values (?, 'Consultorio de prueba', ?, 'contacto@example.com', 'ACTIVO')",
                consultorio, "v9i-" + consultorio.toString().substring(0, 8));
        UUID paciente = UUID.randomUUID();
        jdbc.update("insert into paciente (id, consultorio_id, dni, nombre, apellido, email, telefono) values (?, ?, '44444444', 'Paciente', 'Ficticio', 'paciente@example.com', '+54 11 0000-0001')",
                paciente, consultorio);
        UUID usuario = UUID.randomUUID();
        jdbc.update("insert into usuario (id, consultorio_id, email, password_hash, nombre, rol) values (?, ?, ?, 'x', 'Odontologo Ficticio', 'ODONTOLOGO')",
                usuario, consultorio, "u-" + usuario + "@example.com");
        registro = UUID.randomUUID();
        jdbc.update("insert into odontograma_registro (id, consultorio_id, paciente_id, pieza, cara, estado, situacion, nota, registrado_por) values (?, ?, ?, 16, 'OCLUSAL', 'CARIES', 'EXISTENTE', 'NOTA-FICTICIA', ?)",
                registro, consultorio, paciente, usuario);
        evolucion = UUID.randomUUID();
        jdbc.update("insert into evolucion_clinica (id, consultorio_id, paciente_id, texto, autor_id) values (?, ?, ?, 'TEXTO-CLINICO-FICTICIO', ?)",
                evolucion, consultorio, paciente, usuario);
    }

    @Test
    void updateDelOdontogramaLoAbortaLaBase() {
        assertThatThrownBy(() -> jdbc.update("update odontograma_registro set estado = 'SANO' where id = ?", registro))
                .isInstanceOf(DataAccessException.class).hasMessageContaining("append-only");
        assertThat(jdbc.queryForObject("select estado from odontograma_registro where id = ?", String.class, registro))
                .isEqualTo("CARIES");
    }

    @Test
    void deleteDelOdontogramaLoAbortaLaBase() {
        assertThatThrownBy(() -> jdbc.update("delete from odontograma_registro where id = ?", registro))
                .isInstanceOf(DataAccessException.class).hasMessageContaining("append-only");
        assertThat(jdbc.queryForObject("select count(*) from odontograma_registro where id = ?", Integer.class, registro))
                .isEqualTo(1);
    }

    @Test
    void updateDeLaEvolucionLoAbortaLaBase() {
        assertThatThrownBy(() -> jdbc.update("update evolucion_clinica set texto = 'otro' where id = ?", evolucion))
                .isInstanceOf(DataAccessException.class).hasMessageContaining("append-only");
        assertThat(jdbc.queryForObject("select texto from evolucion_clinica where id = ?", String.class, evolucion))
                .isEqualTo("TEXTO-CLINICO-FICTICIO");
    }

    @Test
    void deleteDeLaEvolucionLoAbortaLaBase() {
        assertThatThrownBy(() -> jdbc.update("delete from evolucion_clinica where id = ?", evolucion))
                .isInstanceOf(DataAccessException.class).hasMessageContaining("append-only");
        assertThat(jdbc.queryForObject("select count(*) from evolucion_clinica where id = ?", Integer.class, evolucion))
                .isEqualTo(1);
    }
}
