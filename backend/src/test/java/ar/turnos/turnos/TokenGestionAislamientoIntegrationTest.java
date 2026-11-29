package ar.turnos.turnos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;

import ar.turnos.shared.tenancy.TenantContext;
import ar.turnos.shared.tenancy.TenantContextAusenteException;

/** Spec "Tokens aislados por consultorio" (la resolución por token es el único acceso sin contexto). */
class TokenGestionAislamientoIntegrationTest extends AbstractTurnosTest {

    private List<TokenGestion> listar() {
        return em.createQuery("select t from TokenGestion t", TokenGestion.class).getResultList();
    }

    @Test
    void listadoPropio() {
        Turno ta = crear(a, "10:00", false);
        Turno tb = crear(b, "10:00", false);
        TenantContext.ejecutarCon(a.consultorio(), () -> tokens.emitir(ta.getId()));
        TenantContext.ejecutarCon(b.consultorio(), () -> tokens.emitir(tb.getId()));

        List<TokenGestion> vistos = comoConsultorio(a.consultorio(), this::listar);
        assertThat(vistos).extracting(TokenGestion::getTurnoId).contains(ta.getId()).doesNotContain(tb.getId());
        assertThat(vistos).allMatch(t -> a.consultorio().equals(t.getConsultorioId()));
    }

    @Test
    void revocacionAjenaFallaComoTurnoInexistenteYElTokenDeBSigueVigente() {
        Turno tb = crear(b, "10:00", false);
        TenantContext.ejecutarCon(b.consultorio(), () -> tokens.emitir(tb.getId()));

        assertThatThrownBy(() -> TenantContext.ejecutarCon(a.consultorio(), () -> tokens.revocar(tb.getId())))
                .isInstanceOf(TurnoNoEncontradoException.class);
        assertThat(jdbc.queryForObject("select count(*) from token_gestion where turno_id = ? and revocado_at is null",
                Integer.class, tb.getId())).isEqualTo(1);
    }

    @Test
    void consultaSinContextoFalla() {
        assertThatThrownBy(() -> tx.execute(status -> listar())).isInstanceOf(TenantContextAusenteException.class);
    }
}
