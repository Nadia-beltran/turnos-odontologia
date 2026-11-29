package ar.turnos.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** RN-SG-03: ninguna respuesta de {@code /api/admin} contiene datos de pacientes ficticios cargados en la base. */
class AdminSinDatosPacientesIntegrationTest extends AbstractAdminTest {

    private static final List<String> DATOS_DE_ZOE = List.of("Zoe", "Prueba-Admin", "99000111", "zoe.paciente@ejemplo.test",
            "+54 11 0000-0001");

    @Autowired
    JsonMapper json;

    @Test
    void listadoMetricasYPatchNoContienenAlPacienteFicticio() throws Exception {
        Clinica c = nuevoConsultorio();
        UUID paciente = UUID.randomUUID();
        jdbc.update("insert into paciente (id, consultorio_id, dni, nombre, apellido, email, telefono) values (?, ?, '99000111', 'Zoe', 'Prueba-Admin', 'zoe.paciente@ejemplo.test', '+54 11 0000-0001')",
                paciente, c.id());
        Instant inicio = Instant.parse("2026-12-10T12:00:00Z");
        jdbc.update("insert into turno (id, consultorio_id, sillon_id, paciente_id, prestacion_id, inicio, fin, estado, origen) "
                + "values (?, ?, (select id from sillon where consultorio_id = ?), ?, "
                + "(select id from prestacion where consultorio_id = ? and nombre = 'Consulta'), ?, ?, 'RESERVADO', 'ONLINE')",
                UUID.randomUUID(), c.id(), c.id(), paciente, c.id(), Timestamp.from(inicio), Timestamp.from(inicio.plusSeconds(1800)));
        jdbc.update("insert into notificacion (id, consultorio_id, tipo, prioridad, destinatario, payload, estado, programada_para) "
                + "values (?, ?, 'RESERVA_CONFIRMADA', 1, 'zoe.paciente@ejemplo.test', "
                + "'{\"nombre\":\"Zoe\",\"apellido\":\"Prueba-Admin\"}'::jsonb, 'PENDIENTE', now())", UUID.randomUUID(), c.id());

        String listado = pedir("/api/admin/consultorios").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String metricas = pedir("/api/admin/metricas").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String patch = cambiar(c.id(), "{\"plan\":\"PAGO\"}").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        for (String respuesta : List.of(listado, metricas, patch)) {
            for (String dato : DATOS_DE_ZOE) {
                assertThat(respuesta).doesNotContain(dato);
            }
        }
    }

    @Test
    void cadaElementoDelListadoTieneExactamenteLosSieteCampos() throws Exception {
        consultorio("ACTIVO", "GRATUITO");

        JsonNode lista = json.readTree(pedir("/api/admin/consultorios").andReturn().getResponse().getContentAsString());

        assertThat(lista).isNotEmpty();
        for (JsonNode elemento : lista) {
            assertThat(elemento.propertyNames()).containsExactlyInAnyOrder("id", "nombre", "slug", "emailContacto", "plan",
                    "estado", "creadoEn");
        }
    }

    @Test
    void elAdminNoAccedeALosPacientesNiALaAgenda() throws Exception {
        mvc.perform(get("/api/pacientes").with(como(admin))).andExpect(status().isForbidden());
        mvc.perform(get("/api/agenda?desde=2026-12-01&hasta=2026-12-02").with(como(admin))).andExpect(status().isForbidden());
    }
}
