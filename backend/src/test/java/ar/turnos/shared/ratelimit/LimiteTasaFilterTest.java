package ar.turnos.shared.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

class LimiteTasaFilterTest {

    private final LimiteTasaFilter filtro = new LimiteTasaFilter(
            PathPatternRequestMatcher.withDefaults().matcher("/api/x/**"), 2, Duration.ofHours(1));

    private MockHttpServletResponse llamar(String uri, String ip) throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", uri);
        req.setRemoteAddr(ip);
        MockHttpServletResponse res = new MockHttpServletResponse();
        filtro.doFilter(req, res, new MockFilterChain());
        return res;
    }

    @Test
    void laRequestSiguienteALaCapacidadRecibe429ProblemDetails() throws Exception {
        assertThat(llamar("/api/x/a", "10.0.0.1").getStatus()).isEqualTo(200);
        assertThat(llamar("/api/x/a", "10.0.0.1").getStatus()).isEqualTo(200);
        MockHttpServletResponse res = llamar("/api/x/a", "10.0.0.1");
        assertThat(res.getStatus()).isEqualTo(429);
        assertThat(res.getContentType()).startsWith("application/problem+json");
    }

    @Test
    void otraIpNoSeVeAfectada() throws Exception {
        llamar("/api/x/a", "10.0.0.1");
        llamar("/api/x/a", "10.0.0.1");
        llamar("/api/x/a", "10.0.0.1");
        assertThat(llamar("/api/x/a", "10.0.0.2").getStatus()).isEqualTo(200);
    }

    @Test
    void unaRutaQueNoCoincideNoConsumeCupo() throws Exception {
        for (int i = 0; i < 5; i++) {
            assertThat(llamar("/api/otra", "10.0.0.1").getStatus()).isEqualTo(200);
        }
        assertThat(llamar("/api/x/a", "10.0.0.1").getStatus()).isEqualTo(200);
    }
}
