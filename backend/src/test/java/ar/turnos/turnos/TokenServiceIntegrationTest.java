package ar.turnos.turnos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.sql.Timestamp;
import java.util.UUID;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;

import ar.turnos.auth.TokenCuentaService;
import ar.turnos.shared.tenancy.TenantContext;
import ar.turnos.turnos.TokenGestionInvalidoException.Motivo;
import ar.turnos.turnos.TokenService.TokenResuelto;

/** Spec appointment-tokens: emisión, un vigente por turno, resolución sin consultorio y revocación. */
class TokenServiceIntegrationTest extends AbstractTurnosTest {

    private <T> T enA(Supplier<T> bloque) {
        return TenantContext.ejecutarCon(a.consultorio(), bloque);
    }

    private String emitir(Turno t) {
        return tokenNuevo(a, t.getId());
    }

    private Motivo motivoAlResolver(String token) {
        try {
            tokens.resolver(token);
            return null;
        } catch (TokenGestionInvalidoException e) {
            return e.getMotivo();
        }
    }

    @Test
    void soloSeGuardaElHashYElVencimientoEsElInicio() {
        Turno t = crear(a, "13:00", false);
        String token = emitir(t);

        assertThat(jdbc.queryForObject("select token_hash from token_gestion where turno_id = ? and revocado_at is null", String.class, t.getId()))
                .isEqualTo(TokenCuentaService.hash(token)).matches("[0-9a-f]{64}");
        assertThat(jdbc.queryForObject("select token_gestion::text from token_gestion where turno_id = ? and revocado_at is null", String.class, t.getId()))
                .doesNotContain(token);
        assertThat(jdbc.queryForObject("select expira_at from token_gestion where turno_id = ? and revocado_at is null", Timestamp.class, t.getId()).toInstant())
                .isEqualTo(z("13:00"));
    }

    @Test
    void tokensDistintosParaTurnosDistintos() {
        String t1 = emitir(crear(a, "10:00", false));
        String t2 = emitir(crear(a, "11:00", false));
        assertThat(t1).isNotEqualTo(t2);
        assertThat(TokenCuentaService.hash(t1)).isNotEqualTo(TokenCuentaService.hash(t2));
    }

    @Test
    void segundoTokenSeRechazaConUnoVigenteYSeAceptaTrasRevocar() {
        Turno t = crear(a, "13:00", false); // el alta ya emite el primero (C-12)
        assertThatThrownBy(() -> enA(() -> tokens.emitir(t.getId()))).isInstanceOf(TokenVigenteExistenteException.class);
        assertThat(jdbc.queryForObject("select count(*) from token_gestion where turno_id = ? and revocado_at is null",
                Integer.class, t.getId())).isEqualTo(1);

        enA(() -> {
            tokens.revocar(t.getId());
            return null;
        });
        enA(() -> tokens.emitir(t.getId()));
        assertThat(jdbc.queryForObject("select count(*) from token_gestion where turno_id = ?", Integer.class, t.getId())).isEqualTo(2);
    }

    @Test
    void resolucionVigenteSinContextoDevuelveTurnoYConsultorio() {
        Turno t = crear(a, "13:00", false);
        reloj.fijar(z("12:00"));
        String token = emitir(t);

        assertThat(TenantContext.actual()).isEmpty();
        assertThat(tokens.resolver(token)).isEqualTo(new TokenResuelto(t.getId(), a.consultorio()));
    }

    private TokenGestionInvalidoException rechazoAlResolver(String token) {
        return catchThrowableOfType(TokenGestionInvalidoException.class, () -> tokens.resolver(token));
    }

    /** C-15 D2: el rechazo identifica el consultorio para poder mostrar su contacto. */
    @Test
    void elRechazoPorRevocadoOVencidoIdentificaElConsultorio() {
        Turno t = crear(a, "13:00", false);
        reloj.fijar(z("12:00"));
        String revocado = emitir(t);
        String vigente = emitir(t); // revoca el anterior
        assertThat(rechazoAlResolver(revocado).getMotivo()).isEqualTo(Motivo.REVOCADO);
        assertThat(rechazoAlResolver(revocado).getConsultorioId()).isEqualTo(a.consultorio());

        reloj.fijar(z("13:00")); // exactamente el inicio: vence
        assertThat(rechazoAlResolver(vigente).getMotivo()).isEqualTo(Motivo.VENCIDO);
        assertThat(rechazoAlResolver(vigente).getConsultorioId()).isEqualTo(a.consultorio());
    }

    @Test
    void elRechazoPorInexistenteNoLlevaConsultorio() {
        TokenGestionInvalidoException e = rechazoAlResolver("token-que-no-existe");

        assertThat(e.getMotivo()).isEqualTo(Motivo.INEXISTENTE);
        assertThat(e.getConsultorioId()).isNull();
    }

    @Test
    void revocadoVencidoEInexistenteDistinguenSuMotivo() {
        Turno t = crear(a, "13:00", false);
        reloj.fijar(z("12:00"));
        String token = emitir(t);

        reloj.fijar(z("13:00"));
        assertThat(motivoAlResolver(token)).isEqualTo(Motivo.VENCIDO);

        reloj.fijar(z("12:00"));
        enA(() -> {
            tokens.revocar(t.getId());
            return null;
        });
        assertThat(motivoAlResolver(token)).isEqualTo(Motivo.REVOCADO);

        assertThat(motivoAlResolver("texto-que-nunca-se-emitio")).isEqualTo(Motivo.INEXISTENTE);
    }

    @Test
    void revocarSinTokenVigenteNoCambiaNada() {
        Turno t = crear(a, "13:00", false); // trae el token del alta (C-12)
        enA(() -> {
            tokens.revocar(t.getId());
            return null;
        });
        Timestamp primera = jdbc.queryForObject("select revocado_at from token_gestion where turno_id = ?", Timestamp.class, t.getId());
        reloj.fijar(z("12:30"));
        enA(() -> {
            tokens.revocar(t.getId());
            return null;
        });
        assertThat(jdbc.queryForObject("select revocado_at from token_gestion where turno_id = ?", Timestamp.class, t.getId()))
                .isEqualTo(primera);
    }

    @Test
    void emitirParaTurnoInexistenteFalla() {
        assertThatThrownBy(() -> enA(() -> tokens.emitir(UUID.randomUUID()))).isInstanceOf(TurnoNoEncontradoException.class);
    }
}
