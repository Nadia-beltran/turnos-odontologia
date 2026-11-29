package ar.turnos.clinica;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import ar.turnos.shared.AbstractIntegrationTest;

/** Spec V9 (design D1 y D3): las restricciones protegen aunque falle el servicio. Datos ficticios. */
class ClinicaSchemaIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    JdbcTemplate jdbc;

    private UUID consultorio;
    private UUID paciente;
    private UUID usuario;

    @BeforeEach
    void datos() {
        consultorio = UUID.randomUUID();
        jdbc.update("insert into consultorio (id, nombre, slug, email_contacto, estado) values (?, 'Consultorio de prueba', ?, 'contacto@example.com', 'ACTIVO')",
                consultorio, "v9-" + consultorio.toString().substring(0, 8));
        paciente = UUID.randomUUID();
        jdbc.update("insert into paciente (id, consultorio_id, dni, nombre, apellido, email, telefono) values (?, ?, '33333333', 'Paciente', 'Ficticio', 'paciente@example.com', '+54 11 0000-0001')",
                paciente, consultorio);
        usuario = UUID.randomUUID();
        jdbc.update("insert into usuario (id, consultorio_id, email, password_hash, nombre, rol) values (?, ?, ?, 'x', 'Odontologo Ficticio', 'ODONTOLOGO')",
                usuario, consultorio, "u-" + usuario + "@example.com");
    }

    private UUID registro(int pieza, String cara, String estado, String situacion, UUID reemplaza) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into odontograma_registro (id, consultorio_id, paciente_id, pieza, cara, estado, situacion, registrado_por, reemplaza_id) values (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                id, consultorio, paciente, pieza, cara, estado, situacion, usuario, reemplaza);
        return id;
    }

    private UUID evolucion(String texto, UUID rectifica) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into evolucion_clinica (id, consultorio_id, paciente_id, texto, autor_id, rectifica_id) values (?, ?, ?, ?, ?, ?)",
                id, consultorio, paciente, texto, usuario, rectifica);
        return id;
    }

    @Test
    void v9QuedaAplicada() {
        assertThat(jdbc.queryForObject("select success from flyway_schema_history where version = '9'", Boolean.class)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(ints = { 11, 48, 51, 85 })
    void piezasFdiValidasSeAceptan(int pieza) {
        registro(pieza, "OCLUSAL", "SANO", "EXISTENTE", null);
    }

    @ParameterizedTest
    @ValueSource(ints = { 19, 20, 56, 99 })
    void piezasInexistentesSeRechazan(int pieza) {
        assertThatThrownBy(() -> registro(pieza, "OCLUSAL", "SANO", "EXISTENTE", null))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void caraEstadoYSituacionFueraDelCatalogoSeRechazan() {
        assertThatThrownBy(() -> registro(11, "TECHO", "SANO", "EXISTENTE", null))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> registro(11, "OCLUSAL", "INVENTADO", "EXISTENTE", null))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> registro(11, "OCLUSAL", "SANO", "TALVEZ", null))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void textoEnBlancoOExcedidoSeRechaza() {
        assertThatThrownBy(() -> evolucion("   ", null)).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> evolucion("a".repeat(5001), null)).isInstanceOf(DataIntegrityViolationException.class);
        evolucion("a".repeat(5000), null);
    }

    @Test
    void unRegistroSeCorrigeUnaSolaVez() {
        UUID original = registro(11, "OCLUSAL", "CARIES", "EXISTENTE", null);
        registro(11, "OCLUSAL", "OBTURADO", "REALIZADO", original);
        assertThatThrownBy(() -> registro(11, "OCLUSAL", "SANO", "EXISTENTE", original))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void unaEvolucionSeRectificaUnaSolaVez() {
        UUID original = evolucion("TEXTO-CLINICO-FICTICIO", null);
        evolucion("NOTA-FICTICIA", original);
        assertThatThrownBy(() -> evolucion("NOTA-FICTICIA", original)).isInstanceOf(DataIntegrityViolationException.class);
    }
}
