package ar.turnos.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

/**
 * Cookie de sesión y CSRF contra un servidor real. Con MockMvc no hay servidor embebido, así que Spring Boot no aplica
 * {@code server.servlet.session.cookie.*}; y el post-procesador {@code csrf()} de otros tests altera el repositorio de
 * tokens del contexto compartido. Por eso estos escenarios se prueban por HTTP.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.flyway.locations=classpath:db/migration,classpath:db/testmigration",
        "app.tick.programado=false" })
class SesionPersistenteIntegrationTest extends AbstractAuthIntegrationTest {

    @LocalServerPort
    int puerto;

    private final HttpClient http = HttpClient.newHttpClient();

    private HttpResponse<String> enviar(String metodo, String ruta, String cookies, String xsrf, String json)
            throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://localhost:" + puerto + ruta))
                .header("Content-Type", "application/json");
        if (cookies != null) {
            b.header("Cookie", cookies);
        }
        if (xsrf != null) {
            b.header("X-XSRF-TOKEN", xsrf);
        }
        b.method(metodo, json == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(json));
        return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static Optional<String> setCookie(HttpResponse<?> r, String nombre) {
        return r.headers().allValues("Set-Cookie").stream().filter(c -> c.startsWith(nombre + "=")).findFirst();
    }

    private static String valor(String setCookie) {
        return setCookie.substring(setCookie.indexOf('=') + 1, setCookie.indexOf(';'));
    }

    @Test
    void laCookieXsrfSaleDesdeLaPrimeraRespuestaYSirveParaElLogin() throws Exception {
        String email = odontologo();

        HttpResponse<String> primera = enviar("GET", "/api/auth/me", null, null, null);
        assertThat(primera.statusCode()).isEqualTo(401);
        String xsrf = setCookie(primera, "XSRF-TOKEN").orElseThrow();
        assertThat(xsrf).doesNotContain("HttpOnly");

        String json = "{\"email\":\"" + email + "\",\"password\":\"" + CLAVE + "\"}";
        assertThat(enviar("POST", "/api/auth/login", null, null, json).statusCode()).isEqualTo(403);
        HttpResponse<String> login = enviar("POST", "/api/auth/login", "XSRF-TOKEN=" + valor(xsrf), valor(xsrf), json);
        assertThat(login.statusCode()).isEqualTo(200);

        // Cookie de sesión: HttpOnly, Secure y SameSite=Lax; el id nunca va en el cuerpo.
        String sesion = setCookie(login, "SESSION").orElseThrow();
        assertThat(sesion).contains("HttpOnly").contains("Secure").containsIgnoringCase("SameSite=Lax");
        assertThat(login.body()).doesNotContain(valor(sesion));
    }

    @Test
    void laSesionQuedaEnLaBaseYVenceALas8HorasDeInactividad() throws Exception {
        String email = odontologo();
        HttpResponse<String> primera = enviar("GET", "/api/auth/me", null, null, null);
        String xsrf = valor(setCookie(primera, "XSRF-TOKEN").orElseThrow());
        HttpResponse<String> login = enviar("POST", "/api/auth/login", "XSRF-TOKEN=" + xsrf, xsrf,
                "{\"email\":\"" + email + "\",\"password\":\"" + CLAVE + "\"}");
        String cookie = "SESSION=" + valor(setCookie(login, "SESSION").orElseThrow());

        // Persistida en la base, con 8 h de inactividad máxima (RN-AU-06).
        List<Long> filas = jdbc.queryForList(
                "select max_inactive_interval from spring_session where principal_name = ("
                        + "select id::text from usuario where email = ?)", Long.class, email);
        assertThat(filas).containsExactly(8L * 3600);
        assertThat(enviar("GET", "/api/auth/me", cookie, null, null).statusCode()).isEqualTo(200);

        // Última request hace 1 h: sigue válida aunque se abrió hace más.
        moverUltimoAcceso(email, 10L * 3600 * 1000, 3600L * 1000);
        assertThat(enviar("GET", "/api/auth/me", cookie, null, null).statusCode()).isEqualTo(200);

        // Última request hace 8 h y 1 min: vencida.
        moverUltimoAcceso(email, 10L * 3600 * 1000, (8L * 3600 + 60) * 1000);
        assertThat(enviar("GET", "/api/auth/me", cookie, null, null).statusCode()).isEqualTo(401);
    }

    /** Reubica la sesión en el pasado: creada hace {@code creadaHace} ms y con su último acceso hace {@code accesoHace} ms. */
    private void moverUltimoAcceso(String email, long creadaHace, long accesoHace) {
        long ahora = System.currentTimeMillis();
        jdbc.update("update spring_session set creation_time = ?, last_access_time = ?, expiry_time = ? + max_inactive_interval * 1000 "
                + "where principal_name = (select id::text from usuario where email = ?)",
                ahora - creadaHace, ahora - accesoHace, ahora - accesoHace, email);
    }
}
