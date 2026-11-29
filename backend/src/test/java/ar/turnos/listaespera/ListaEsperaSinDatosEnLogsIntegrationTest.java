package ar.turnos.listaespera;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;

import ar.turnos.shared.tenancy.TenantContext;
import ar.turnos.turnos.CanceladoPor;
import ar.turnos.turnos.OrigenTurno;
import ar.turnos.turnos.Turno;
import ar.turnos.turnos.TurnoService;

/** RN-SG-01 y RN-SG-06: inscripción, oferta y aceptación de un paciente ficticio no dejan sus datos ni tokens en los logs. */
@ExtendWith(OutputCaptureExtension.class)
class ListaEsperaSinDatosEnLogsIntegrationTest extends AbstractListaEsperaTest {

    @Autowired
    TurnoService turnos;

    @Test
    void inscripcionOfertaYAceptacionNoFiltranDatosNiTokens(CapturedOutput salida) throws Exception {
        String nombre = "Xenofonte";
        String apellido = "Quirogaficticio";
        String dni = "30999111";
        String email = "sin.fuga.espera@example.com";
        String telefono = "+54 11 9999-1111";

        mvc.perform(post("/api/public/c/" + slug(a.consultorio()) + "/lista-espera").contentType(MediaType.APPLICATION_JSON)
                .content("{\"fechaDesde\":\"2026-12-02\",\"fechaHasta\":\"2026-12-20\",\"nombre\":\"" + nombre + "\",\"apellido\":\"" + apellido
                        + "\",\"dni\":\"" + dni + "\",\"email\":\"" + email + "\",\"telefono\":\"" + telefono + "\"}"))
                .andExpect(status().isCreated());
        String tokenBaja = tokenBajaDelEmail(a.consultorio());

        Instant inicio = Instant.parse("2026-12-03T13:00:00Z");
        Turno t = TenantContext.ejecutarCon(a.consultorio(), () -> turnos.crear(a.paciente(), a.consulta(), inicio, OrigenTurno.CONSULTORIO, false));
        TenantContext.ejecutarCon(a.consultorio(), () -> turnos.cancelar(t.getId(), CanceladoPor.CONSULTORIO));
        String link = jdbc.queryForObject("select payload->>'link' from notificacion where consultorio_id = ? and tipo = 'OFERTA_HUECO'",
                String.class, a.consultorio());
        String tokenOferta = link.substring(link.lastIndexOf('/') + 1);
        mvc.perform(post("/api/public/ofertas/" + tokenOferta + "/aceptar")).andExpect(status().isOk());

        assertThat(salida.getAll()).doesNotContain(nombre, apellido, dni, email, telefono, tokenBaja, tokenOferta);
        assertThat(contar("select count(*) from oferta_envio where token_hash ~ '^[0-9a-f]{64}$' and consultorio_id = ?", a.consultorio()))
                .isEqualTo(1);
        assertThat(contar("select count(*) from inscripcion_espera where token_baja_hash ~ '^[0-9a-f]{64}$' and consultorio_id = ?", a.consultorio()))
                .isEqualTo(1);
    }
}
