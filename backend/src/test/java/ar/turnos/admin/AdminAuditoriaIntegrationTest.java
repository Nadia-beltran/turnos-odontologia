package ar.turnos.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

/** Spec saas-administration "Cambios de administración auditados" (C-23 D3). */
class AdminAuditoriaIntegrationTest extends AbstractAdminTest {

    @Test
    void laSuspensionQuedaConElConsultorioAfectadoElActorLaIpYElEstadoPrevio() throws Exception {
        UUID id = consultorio("ACTIVO", "GRATUITO");

        cambiar(id, "{\"estado\":\"SUSPENDIDO\"}").andExpect(status().isOk());

        Map<String, Object> fila = jdbc.queryForMap("select consultorio_id, usuario_id, actor_tipo, host(ip) as ip, datos::text as datos "
                + "from auditoria where accion = 'CONSULTORIO_SUSPENDIDO' and entidad_id = ?", id);
        assertThat(fila).containsEntry("consultorio_id", id).containsEntry("usuario_id", admin.usuarioId())
                .containsEntry("actor_tipo", "USUARIO").containsEntry("ip", IP_ADMIN);
        assertThat((String) fila.get("datos")).contains("\"anterior\": \"ACTIVO\"").contains("\"nuevo\": \"SUSPENDIDO\"");
    }

    @Test
    void elCambioDePlanYLaReactivacionTienenSuPropiaAccion() throws Exception {
        UUID id = consultorio("SUSPENDIDO", "GRATUITO");

        cambiar(id, "{\"plan\":\"PAGO\"}").andExpect(status().isOk());
        cambiar(id, "{\"estado\":\"ACTIVO\"}").andExpect(status().isOk());

        assertThat(acciones(id)).containsExactly("CONSULTORIO_PLAN_CAMBIADO", "CONSULTORIO_REACTIVADO");
    }

    @Test
    void planYEstadoEnLaMismaRequestDejanDosFilas() throws Exception {
        UUID id = consultorio("ACTIVO", "GRATUITO");

        cambiar(id, "{\"plan\":\"PAGO\",\"estado\":\"SUSPENDIDO\"}").andExpect(status().isOk());

        assertThat(acciones(id)).containsExactlyInAnyOrder("CONSULTORIO_PLAN_CAMBIADO", "CONSULTORIO_SUSPENDIDO");
        assertThat(estadoDe(id)).isEqualTo("SUSPENDIDO");
        assertThat(planDe(id)).isEqualTo("PAGO");
    }

    @Test
    void sinFilaEnErroresNiEnValoresIguales() throws Exception {
        UUID activo = consultorio("ACTIVO", "GRATUITO");
        UUID pendiente = consultorio("PENDIENTE_VERIFICACION", "GRATUITO");

        cambiar(activo, "{\"plan\":\"PREMIUM\"}").andExpect(status().isBadRequest());
        cambiar(activo, "{}").andExpect(status().isBadRequest());
        cambiar(UUID.randomUUID(), "{\"plan\":\"PAGO\"}").andExpect(status().isNotFound());
        cambiar(pendiente, "{\"plan\":\"PAGO\",\"estado\":\"SUSPENDIDO\"}").andExpect(status().isConflict());
        cambiar(activo, "{\"estado\":\"ACTIVO\",\"plan\":\"GRATUITO\"}").andExpect(status().isOk());

        assertThat(acciones(activo)).isEqualTo(List.of());
        assertThat(acciones(pendiente)).isEmpty();
    }
}
