package ar.turnos.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

/** Spec user-session "Bloqueo por intentos fallidos" (RN-AU-05, design D8) con un reloj controlable. */
@Import(BloqueoLoginIntegrationTest.RelojDePrueba.class)
class BloqueoLoginIntegrationTest extends AbstractAuthIntegrationTest {

    /** Reloj mutable: el test lo avanza sin esperar. */
    static class RelojMutable extends Clock {

        private volatile Instant ahora = Instant.now();

        void avanzar(Duration d) {
            ahora = ahora.plus(d);
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return ahora;
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class RelojDePrueba {

        @Bean
        @Primary
        RelojMutable relojMutable() {
            return new RelojMutable();
        }
    }

    @org.springframework.beans.factory.annotation.Autowired
    RelojMutable reloj;

    private int intentos(String email) {
        return jdbc.queryForObject("select intentos_fallidos from usuario where email = ?", Integer.class, email);
    }

    @Test
    void elQuintoFalloBloqueaAunqueDespuesLaClaveSeaCorrecta() throws Exception {
        String email = odontologo();
        for (int i = 0; i < 4; i++) {
            assertThat(login(email, "incorrecta-123").getResponse().getStatus()).isEqualTo(401);
        }
        assertThat(intentos(email)).isEqualTo(4);

        assertThat(login(email, "incorrecta-123").getResponse().getStatus()).isEqualTo(401);
        var conClaveCorrecta = login(email, CLAVE);

        assertThat(conClaveCorrecta.getResponse().getStatus()).isEqualTo(401);
        assertThat(sesion(conClaveCorrecta)).isNull();
    }

    @Test
    void elBloqueoTerminaA_Los15MinutosY1Segundo() throws Exception {
        String email = odontologo();
        for (int i = 0; i < 5; i++) {
            login(email, "incorrecta-123");
        }
        reloj.avanzar(Duration.ofMinutes(14));
        assertThat(login(email, CLAVE).getResponse().getStatus()).isEqualTo(401);

        reloj.avanzar(Duration.ofMinutes(1).plusSeconds(1));
        var r = login(email, CLAVE);

        assertThat(r.getResponse().getStatus()).isEqualTo(200);
        assertThat(sesion(r)).isNotNull();
        assertThat(intentos(email)).isZero();
    }

    @Test
    void losFallosNoConsecutivosNoBloquean() throws Exception {
        String email = odontologo();
        for (int i = 0; i < 4; i++) {
            login(email, "incorrecta-123");
        }
        assertThat(login(email, CLAVE).getResponse().getStatus()).isEqualTo(200);
        assertThat(intentos(email)).isZero();

        for (int i = 0; i < 4; i++) {
            login(email, "incorrecta-123");
        }

        assertThat(login(email, CLAVE).getResponse().getStatus()).isEqualTo(200);
    }
}
