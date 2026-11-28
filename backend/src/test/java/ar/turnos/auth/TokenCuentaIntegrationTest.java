package ar.turnos.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import ar.turnos.shared.AbstractIntegrationTest;
import ar.turnos.shared.tenancy.TenantContext;

/** Spec account-registration "Tokens de cuenta guardados solo como hash" y consumo de un solo uso (design D4). */
class TokenCuentaIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    TokenCuentaService tokens;

    @Autowired
    UsuarioRepository usuarios;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    TransactionTemplate tx;

    private Usuario usuario() {
        UUID consultorio = UUID.randomUUID();
        jdbc.update("insert into consultorio (id, nombre, slug, email_contacto, estado) values (?, 'Consultorio de prueba', ?, 'contacto@example.com', 'ACTIVO')",
                consultorio, "tok-" + consultorio.toString().substring(0, 8));
        UUID id = UUID.randomUUID();
        jdbc.update("insert into usuario (id, consultorio_id, email, password_hash, nombre, rol) values (?, ?, ?, 'x', 'Ana Ficticia', 'ODONTOLOGO')",
                id, consultorio, id + "@example.com");
        return TenantContext.ejecutarCon(consultorio, () -> usuarios.findById(id).orElseThrow());
    }

    private String emitir(Usuario u, TipoToken tipo) {
        return tx.execute(s -> tokens.emitir(u, tipo));
    }

    @Test
    void hashEsSha256HexadecimalDe64Caracteres() {
        // SHA-256("abc") conocido
        assertThat(TokenCuentaService.hash("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }

    @Test
    void soloSeGuardaElHash() {
        Usuario u = usuario();
        String token = emitir(u, TipoToken.VERIFICACION_EMAIL);

        List<String> hashes = jdbc.queryForList("select token_hash from token_cuenta where usuario_id = ?", String.class, u.getId());
        assertThat(hashes).hasSize(1);
        assertThat(hashes.get(0)).matches("[0-9a-f]{64}").isEqualTo(TokenCuentaService.hash(token)).isNotEqualTo(token);
        assertThat(token.length()).isGreaterThanOrEqualTo(43); // 256 bits en Base64 URL
    }

    @Test
    void tokenVigenteSeConsumeUnaSolaVez() {
        Usuario u = usuario();
        String token = emitir(u, TipoToken.RECUPERACION_CONTRASENA);

        TokenConsumido c = tokens.consumir(token, TipoToken.RECUPERACION_CONTRASENA);

        assertThat(c.usuarioId()).isEqualTo(u.getId());
        assertThat(c.consultorioId()).isEqualTo(u.getConsultorioId());
        assertThatThrownBy(() -> tokens.consumir(token, TipoToken.RECUPERACION_CONTRASENA))
                .isInstanceOfSatisfying(TokenInvalidoException.class, e -> assertThat(e.isVencido()).isFalse());
    }

    @Test
    void tokenDeOtroTipoOInexistenteSeRechaza() {
        Usuario u = usuario();
        String token = emitir(u, TipoToken.VERIFICACION_EMAIL);

        assertThatThrownBy(() -> tokens.consumir(token, TipoToken.RECUPERACION_CONTRASENA))
                .isInstanceOf(TokenInvalidoException.class);
        assertThatThrownBy(() -> tokens.consumir("nunca-emitido", TipoToken.VERIFICACION_EMAIL))
                .isInstanceOf(TokenInvalidoException.class);
    }

    @Test
    void tokenVencidoSeRechazaConMarcaDeVencido() {
        Usuario u = usuario();
        String token = emitir(u, TipoToken.VERIFICACION_EMAIL);
        jdbc.update("update token_cuenta set expira_at = now() - interval '1 minute' where token_hash = ?",
                TokenCuentaService.hash(token));

        assertThatThrownBy(() -> tokens.consumir(token, TipoToken.VERIFICACION_EMAIL))
                .isInstanceOfSatisfying(TokenInvalidoException.class, e -> assertThat(e.isVencido()).isTrue());
    }

    @Test
    void dosConsumosSimultaneosDejanUnoSoloExitoso() throws Exception {
        Usuario u = usuario();
        String token = emitir(u, TipoToken.RECUPERACION_CONTRASENA);
        int hilos = 4;
        ExecutorService pool = Executors.newFixedThreadPool(hilos);
        CountDownLatch salida = new CountDownLatch(1);
        List<Future<Boolean>> resultados = new ArrayList<>();
        for (int i = 0; i < hilos; i++) {
            Callable<Boolean> tarea = () -> {
                salida.await();
                try {
                    tokens.consumir(token, TipoToken.RECUPERACION_CONTRASENA);
                    return true;
                } catch (TokenInvalidoException e) {
                    return false;
                }
            };
            resultados.add(pool.submit(tarea));
        }
        salida.countDown();
        int exitosos = 0;
        for (Future<Boolean> f : resultados) {
            if (f.get()) {
                exitosos++;
            }
        }
        pool.shutdown();
        assertThat(exitosos).isEqualTo(1);
    }
}
