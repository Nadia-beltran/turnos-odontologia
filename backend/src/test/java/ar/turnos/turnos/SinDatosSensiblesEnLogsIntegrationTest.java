package ar.turnos.turnos;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import ar.turnos.pacientes.Paciente;
import ar.turnos.pacientes.PacienteService;
import ar.turnos.shared.tenancy.TenantContext;
import ar.turnos.turnos.TurnoService.Reprogramacion;

/** RN-SG-01 y RN-SG-06: ni tokens en claro ni datos del paciente en logs; los tokens tampoco en auditoría. */
@ExtendWith(OutputCaptureExtension.class)
class SinDatosSensiblesEnLogsIntegrationTest extends AbstractTurnosTest {

    @Autowired
    PacienteService pacientes;

    @Test
    void altasTokensYReprogramacionNoFiltranDatos(CapturedOutput salida) {
        String dni = "44444444";
        String email = "sin.fuga@example.com";
        String telefono = "+54 11 0000-0044";

        Paciente p = TenantContext.ejecutarCon(a.consultorio(), () -> pacientes.alta(dni, "Paciente", "Ficticio", email, telefono, null));
        Turno t = TenantContext.ejecutarCon(a.consultorio(),
                () -> turnos.crear(p.getId(), a.consulta(), z("10:00"), OrigenTurno.ONLINE, false));
        String tokenViejo = TenantContext.ejecutarCon(a.consultorio(), () -> tokens.emitir(t.getId()));
        Reprogramacion r = TenantContext.ejecutarCon(a.consultorio(),
                () -> turnos.reprogramar(t.getId(), Instant.parse("2026-12-02T15:00:00Z")));

        assertThat(salida.getAll()).doesNotContain(dni, email, telefono, tokenViejo, r.token());
        String auditoria = jdbc.queryForObject(
                "select coalesce(string_agg(coalesce(datos::text, '') || ' ' || accion, ' '), '') from auditoria where consultorio_id = ?",
                String.class, a.consultorio());
        assertThat(auditoria).contains("TURNO_REPROGRAMADO").doesNotContain(tokenViejo, r.token());
    }
}
