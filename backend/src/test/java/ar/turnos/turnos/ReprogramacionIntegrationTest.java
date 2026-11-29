package ar.turnos.turnos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;

import ar.turnos.shared.tenancy.TenantContext;
import ar.turnos.turnos.TokenGestionInvalidoException.Motivo;
import ar.turnos.turnos.TurnoService.Reprogramacion;

/** Spec appointment-lifecycle "Reprogramación atómica" y appointment-tokens "Rotación al reprogramar". */
class ReprogramacionIntegrationTest extends AbstractTurnosTest {

    private static final Instant MANANA_15 = Instant.parse("2026-12-02T15:00:00Z");

    private <T> T enA(Supplier<T> bloque) {
        return TenantContext.ejecutarCon(a.consultorio(), bloque);
    }

    private Turno confirmadoConToken(String hora) {
        Turno t = crear(a, hora, false);
        enA(() -> turnos.confirmar(t.getId()));
        return t;
    }

    private Motivo motivo(String token) {
        try {
            tokens.resolver(token);
            return null;
        } catch (TokenGestionInvalidoException e) {
            return e.getMotivo();
        }
    }

    @Test
    void reprogramacionExitosaRotaElTokenYAvisaPorElHorarioOriginal() {
        reloj.fijar(z("08:00"));
        Turno original = confirmadoConToken("10:00");
        String tokenViejo = enA(() -> tokens.emitir(original.getId()));

        Reprogramacion r = enA(() -> turnos.reprogramar(original.getId(), MANANA_15));

        assertThat(estado(original.getId())).isEqualTo("REPROGRAMADO");
        var nuevo = jdbc.queryForMap("select estado, turno_origen_id, es_sobreturno, paciente_id, prestacion_id, inicio, fin from turno where id = ?", r.turno().getId());
        assertThat(nuevo).containsEntry("estado", "RESERVADO").containsEntry("turno_origen_id", original.getId())
                .containsEntry("es_sobreturno", false).containsEntry("paciente_id", a.paciente()).containsEntry("prestacion_id", a.consulta());
        assertThat(((Timestamp) nuevo.get("inicio")).toInstant()).isEqualTo(MANANA_15);
        assertThat(((Timestamp) nuevo.get("fin")).toInstant()).isEqualTo(MANANA_15.plusSeconds(1800));

        assertThat(motivo(tokenViejo)).isEqualTo(Motivo.REVOCADO);
        assertThat(r.token()).isNotEqualTo(tokenViejo);
        assertThat(tokens.resolver(r.token()).turnoId()).isEqualTo(r.turno().getId());

        assertThat(avisos.recibidos()).singleElement().satisfies(av -> {
            assertThat(av.turnoId()).isEqualTo(original.getId());
            assertThat(av.inicio()).isEqualTo(z("10:00"));
            assertThat(av.fin()).isEqualTo(z("10:30"));
            assertThat(av.motivo()).isEqualTo(TurnoEstado.REPROGRAMADO);
        });
        assertThat(jdbc.queryForObject("select datos->>'turnoNuevoId' from auditoria where accion = 'TURNO_REPROGRAMADO' and entidad_id = ?",
                String.class, original.getId())).isEqualTo(r.turno().getId().toString());
    }

    @Test
    void horarioNuevoOcupadoDejaTodoIntactoYSinAviso() {
        reloj.fijar(z("08:00"));
        Turno original = confirmadoConToken("10:00");
        String token = enA(() -> tokens.emitir(original.getId()));
        UUID otro = paciente(a.consultorio(), "22222222");
        crear(a, otro, a.consulta(), MANANA_15, false);
        int antes = turnosDe(a.consultorio());

        assertThatThrownBy(() -> enA(() -> turnos.reprogramar(original.getId(), MANANA_15))).isInstanceOf(HorarioOcupadoException.class);

        assertThat(estado(original.getId())).isEqualTo("CONFIRMADO");
        assertThat(turnosDe(a.consultorio())).isEqualTo(antes);
        assertThat(tokens.resolver(token).turnoId()).isEqualTo(original.getId());
        assertThat(avisos.recibidos()).isEmpty();
        assertThat(auditorias("TURNO_REPROGRAMADO", original.getId())).isZero();
    }

    @Test
    void corrimientoDentroDelPropioHorarioSeAcepta() {
        Turno original = crear(a, "10:00", false);
        Reprogramacion r = enA(() -> turnos.reprogramar(original.getId(), z("10:15")));
        assertThat(r.turno().getInicio()).isEqualTo(z("10:15"));
        assertThat(r.turno().getFin()).isEqualTo(z("10:45"));
        assertThat(estado(original.getId())).isEqualTo("REPROGRAMADO");
    }

    @Test
    void reprogramarUnReprogramadoSeRechazaSinCrearNada() {
        Turno original = crear(a, "10:00", false);
        enA(() -> turnos.reprogramar(original.getId(), MANANA_15));
        int antes = turnosDe(a.consultorio());

        assertThatThrownBy(() -> enA(() -> turnos.reprogramar(original.getId(), MANANA_15.plusSeconds(7200))))
                .isInstanceOf(TransicionInvalidaException.class);
        assertThat(turnosDe(a.consultorio())).isEqualTo(antes);
    }
}
