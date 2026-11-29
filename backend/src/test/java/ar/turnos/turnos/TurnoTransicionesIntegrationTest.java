package ar.turnos.turnos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Timestamp;
import java.util.UUID;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import ar.turnos.shared.tenancy.TenantContext;
import jakarta.persistence.OptimisticLockException;

/** Spec appointment-lifecycle: transiciones, asistencia, idempotencia, auditoría y concurrencia de estados. */
class TurnoTransicionesIntegrationTest extends AbstractTurnosTest {

    private Turno crearEn(String hora) {
        return crear(a, hora, false);
    }

    private <T> T enA(Supplier<T> bloque) {
        return TenantContext.ejecutarCon(a.consultorio(), bloque);
    }

    private String previo(String accion, UUID id) {
        return jdbc.queryForObject("select datos->>'estadoPrevio' from auditoria where accion = ? and entidad_id = ?", String.class,
                accion, id);
    }

    @Test
    void confirmacionYConfirmacionRepetidaSinAuditoriaNueva() {
        Turno t = crearEn("13:00");
        enA(() -> turnos.confirmar(t.getId()));
        assertThat(estado(t.getId())).isEqualTo("CONFIRMADO");
        assertThat(auditorias("TURNO_CONFIRMADO", t.getId())).isEqualTo(1);

        enA(() -> turnos.confirmar(t.getId()));
        assertThat(estado(t.getId())).isEqualTo("CONFIRMADO");
        assertThat(auditorias("TURNO_CONFIRMADO", t.getId())).isEqualTo(1);
    }

    @Test
    void cancelacionGuardaQuienYCuandoYAudita() {
        Turno t = crearEn("13:00");
        enA(() -> turnos.confirmar(t.getId()));
        reloj.fijar(z("08:00"));
        enA(() -> turnos.cancelar(t.getId(), CanceladoPor.PACIENTE));

        var fila = jdbc.queryForMap("select estado, cancelado_por, cancelado_at from turno where id = ?", t.getId());
        assertThat(fila).containsEntry("estado", "CANCELADO").containsEntry("cancelado_por", "PACIENTE");
        assertThat(((Timestamp) fila.get("cancelado_at")).toInstant()).isEqualTo(z("08:00"));
        assertThat(previo("TURNO_CANCELADO", t.getId())).isEqualTo("CONFIRMADO");
        assertThat(jdbc.queryForObject("select entidad from auditoria where accion = 'TURNO_CANCELADO' and entidad_id = ?",
                String.class, t.getId())).isEqualTo("turno");
    }

    @Test
    void transicionesInvalidasNoCambianNadaNiAuditan() {
        Turno cancelado = crearEn("10:00");
        enA(() -> turnos.cancelar(cancelado.getId(), CanceladoPor.CONSULTORIO));
        assertThatThrownBy(() -> enA(() -> turnos.confirmar(cancelado.getId()))).isInstanceOf(TransicionInvalidaException.class);
        assertThat(estado(cancelado.getId())).isEqualTo("CANCELADO");
        assertThat(auditorias("TURNO_CONFIRMADO", cancelado.getId())).isZero();

        Turno atendido = crearEn("11:00");
        reloj.fijar(z("11:10"));
        enA(() -> turnos.registrarAsistencia(atendido.getId(), TurnoEstado.ATENDIDO));
        assertThatThrownBy(() -> enA(() -> turnos.cancelar(atendido.getId(), CanceladoPor.CONSULTORIO)))
                .isInstanceOf(TransicionInvalidaException.class);
        assertThat(estado(atendido.getId())).isEqualTo("ATENDIDO");
        assertThat(auditorias("TURNO_CANCELADO", atendido.getId())).isZero();
        assertThat(avisos.recibidos()).extracting(TurnoLiberado::turnoId).containsExactly(cancelado.getId());
    }

    @Test
    void asistenciaAntesDelInicioSeRechazaYDespuesSeAcepta() {
        Turno t = crearEn("13:00");
        reloj.fijar(z("12:59"));
        assertThatThrownBy(() -> enA(() -> turnos.registrarAsistencia(t.getId(), TurnoEstado.AUSENTE)))
                .isInstanceOf(TransicionInvalidaException.class);
        assertThat(estado(t.getId())).isEqualTo("RESERVADO");
        assertThat(auditorias("TURNO_ASISTENCIA_REGISTRADA", t.getId())).isZero();

        reloj.fijar(z("13:10"));
        enA(() -> turnos.registrarAsistencia(t.getId(), TurnoEstado.ATENDIDO));
        assertThat(estado(t.getId())).isEqualTo("ATENDIDO");
        assertThat(previo("TURNO_ASISTENCIA_REGISTRADA", t.getId())).isEqualTo("RESERVADO");
    }

    @Test
    void asistenciaEnElInstanteDeInicio() {
        Turno t = crearEn("13:00");
        reloj.fijar(z("13:00"));
        enA(() -> turnos.registrarAsistencia(t.getId(), TurnoEstado.ATENDIDO));
        assertThat(estado(t.getId())).isEqualTo("ATENDIDO");
    }

    @Test
    void correccionDeAusenteAAtendidoGuardaElEstadoPrevio() {
        Turno t = crearEn("13:00");
        reloj.fijar(z("14:00"));
        enA(() -> turnos.registrarAsistencia(t.getId(), TurnoEstado.AUSENTE));
        enA(() -> turnos.corregirAsistencia(t.getId(), TurnoEstado.ATENDIDO));
        assertThat(estado(t.getId())).isEqualTo("ATENDIDO");
        assertThat(previo("TURNO_ASISTENCIA_CORREGIDA", t.getId())).isEqualTo("AUSENTE");
    }

    @Test
    void turnoCanceladoSigueExistiendo() {
        Turno t = crearEn("13:00");
        enA(() -> turnos.cancelar(t.getId(), CanceladoPor.SISTEMA));
        assertThat(comoConsultorio(a.consultorio(), () -> em.find(Turno.class, t.getId())).getEstado())
                .isEqualTo(TurnoEstado.CANCELADO);
    }

    @Test
    void cancelacionYConfirmacionConcurrentesLaSegundaFalla() {
        Turno creado = crearEn("13:00");
        Turno paraCancelar = comoConsultorio(a.consultorio(), () -> em.find(Turno.class, creado.getId()));
        Turno paraConfirmar = comoConsultorio(a.consultorio(), () -> em.find(Turno.class, creado.getId()));
        paraCancelar.cancelar(CanceladoPor.CONSULTORIO, z("08:00"));
        paraConfirmar.confirmar();

        comoConsultorio(a.consultorio(), () -> em.merge(paraCancelar));
        assertThatThrownBy(() -> comoConsultorio(a.consultorio(), () -> em.merge(paraConfirmar)))
                .isInstanceOfAny(ObjectOptimisticLockingFailureException.class, OptimisticLockException.class);
        assertThat(estado(creado.getId())).isEqualTo("CANCELADO");
    }
}
