package ar.turnos.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.event.EventListener;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import ar.turnos.consultorio.ConsultorioRegistrado;
import ar.turnos.shared.tenancy.TenantContext;

/** Spec account-registration: alta transaccional, validación, BCrypt, email existente y slug. */
@Import(RegistroIntegrationTest.ListenerDePrueba.class)
class RegistroIntegrationTest extends AbstractAuthIntegrationTest {

    static final AtomicBoolean FALLAR = new AtomicBoolean();
    static final AtomicReference<String> VISTO = new AtomicReference<>();

    /** Hace de listener de C-08: observa dónde se publica el evento y, a pedido, falla. */
    @TestConfiguration(proxyBeanMethods = false)
    static class ListenerDePrueba {

        @Bean
        Object listenerRegistro() {
            return new Object() {
                @EventListener
                @Order(Ordered.LOWEST_PRECEDENCE) // después del seed de C-08: así la falla ocurre con la configuración ya creada
                void alRegistrar(ConsultorioRegistrado e) {
                    VISTO.set(e.consultorioId() + "|" + TenantContext.actual().orElse(null) + "|"
                            + TransactionSynchronizationManager.isActualTransactionActive());
                    if (FALLAR.get()) {
                        throw new IllegalStateException("falla de prueba a mitad del alta");
                    }
                }
            };
        }
    }

    @AfterEach
    void limpiar() {
        FALLAR.set(false);
    }

    private ResultActions registrar(String nombreConsultorio, String email, String password) throws Exception {
        String json = "{\"nombreConsultorio\":" + (nombreConsultorio == null ? "null" : "\"" + nombreConsultorio + "\"")
                + ",\"nombre\":\"Ana Ficticia\",\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
        return mvc.perform(post("/api/auth/registro").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private int contar(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    @Test
    void registroExitosoCreaTodoEnUnaTransaccion() throws Exception {
        String email = email();

        registrar("Consultorio Prueba Norte", email, "clave-ficticia-12").andExpect(status().isAccepted());

        UUID consultorio = jdbc.queryForObject("select id from consultorio where email_contacto = ?", UUID.class, email);
        assertThat(jdbc.queryForMap("select estado, plan, nombre from consultorio where id = ?", consultorio))
                .containsEntry("estado", "PENDIENTE_VERIFICACION").containsEntry("plan", "GRATUITO")
                .containsEntry("nombre", "Consultorio Prueba Norte");
        assertThat(jdbc.queryForMap("select rol, email_verificado, consultorio_id from usuario where email = ?", email))
                .containsEntry("rol", "ODONTOLOGO").containsEntry("email_verificado", false)
                .containsEntry("consultorio_id", consultorio);
        assertThat(jdbc.queryForList("select nombre from sillon where consultorio_id = ?", String.class, consultorio))
                .containsExactly("Sillón 1");
        assertThat(jdbc.queryForList("select nombre || ':' || duracion_min from prestacion where consultorio_id = ? and activa and reservable_online order by nombre",
                String.class, consultorio))
                .containsExactly("Arreglo/obturación:45", "Consulta:30", "Control:20", "Extracción:60", "Limpieza:45");
        assertThat(jdbc.queryForList("select dia_semana || ' ' || hora_inicio || '-' || hora_fin from horario_atencion where consultorio_id = ? order by dia_semana",
                String.class, consultorio))
                .containsExactly("1 09:00:00-18:00:00", "2 09:00:00-18:00:00", "3 09:00:00-18:00:00",
                        "4 09:00:00-18:00:00", "5 09:00:00-18:00:00");
        assertThat(contar("select count(*) from token_cuenta where consultorio_id = ? and tipo = 'VERIFICACION_EMAIL'", consultorio))
                .isEqualTo(1);
        assertThat(jdbc.queryForMap("select tipo, estado, consultorio_id from notificacion where destinatario = ?", email))
                .containsEntry("tipo", "VERIFICACION_EMAIL").containsEntry("estado", "PENDIENTE")
                .containsEntry("consultorio_id", consultorio);
    }

    @Test
    void elEventoSePublicaDentroDeLaTransaccionYDelContextoDelConsultorio() throws Exception {
        String email = email();

        registrar("Consultorio Evento", email, "clave-ficticia-12").andExpect(status().isAccepted());

        UUID consultorio = jdbc.queryForObject("select id from consultorio where email_contacto = ?", UUID.class, email);
        assertThat(VISTO.get()).isEqualTo(consultorio + "|" + consultorio + "|true");
    }

    @Test
    void elEmailSeNormaliza() throws Exception {
        String email = email();

        registrar("Consultorio Normal", " " + email.toUpperCase() + " ", "clave-ficticia-12").andExpect(status().isAccepted());

        assertThat(contar("select count(*) from usuario where email = ?", email)).isEqualTo(1);
    }

    @Test
    void laContrasenaSeGuardaConBcrypt() throws Exception {
        String email = email();

        registrar("Consultorio Hash", email, "clave-ficticia-123").andExpect(status().isAccepted());

        String hash = jdbc.queryForObject("select password_hash from usuario where email = ?", String.class, email);
        assertThat(hash).startsWith("$2").doesNotContain("clave-ficticia-123");
        assertThat(encoder.matches("clave-ficticia-123", hash)).isTrue();
    }

    @Test
    void contrasenaDe9CaracteresSeRechazaYNoCreaNada() throws Exception {
        String email = email();

        registrar("Consultorio Corto", email, "123456789")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(hasItem("password")));

        assertThat(contar("select count(*) from consultorio where email_contacto = ?", email)).isZero();
        assertThat(contar("select count(*) from usuario where email = ?", email)).isZero();
    }

    @Test
    void contrasenaDe10CaracteresSeAcepta() throws Exception {
        registrar("Consultorio Diez", email(), "1234567890").andExpect(status().isAccepted());
    }

    @Test
    void campoFaltanteResponde400ConElCampo() throws Exception {
        registrar(null, email(), "clave-ficticia-12")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field").value(hasItem("nombreConsultorio")));
    }

    @Test
    void emailExistenteResponde202IgualYNoCreaDatos() throws Exception {
        String email = email();
        String nuevo = registrar("Consultorio Original", email, "clave-ficticia-12")
                .andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
        int consultorios = contar("select count(*) from consultorio");
        int notificaciones = contar("select count(*) from notificacion where destinatario = ?", email);

        String repetido = registrar("Consultorio Otro", email.toUpperCase(), "otra-clave-ficticia")
                .andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();

        assertThat(repetido).isEqualTo(nuevo);
        assertThat(contar("select count(*) from consultorio")).isEqualTo(consultorios);
        assertThat(contar("select count(*) from usuario where email = ?", email)).isEqualTo(1);
        assertThat(contar("select count(*) from notificacion where destinatario = ?", email)).isEqualTo(notificaciones);
    }

    @Test
    void slugRepetidoRecibeOtroSlugSinFallar() throws Exception {
        String nombre = "Consultorio Ñandú Sur " + UUID.randomUUID().toString().substring(0, 4).replaceAll("[0-9]", "x");
        registrar(nombre, email(), "clave-ficticia-12").andExpect(status().isAccepted());
        registrar(nombre, email(), "clave-ficticia-12").andExpect(status().isAccepted());

        var slugs = jdbc.queryForList("select slug from consultorio where nombre = ?", String.class, nombre);
        assertThat(slugs).hasSize(2).doesNotHaveDuplicates().allMatch(s -> s.matches("[a-z0-9-]{3,60}"));
    }

    @Test
    void siFallaAMitadDelAltaNoQuedaNada() throws Exception {
        String email = email();
        FALLAR.set(true);

        registrar("Consultorio Falla", email, "clave-ficticia-12").andExpect(status().is5xxServerError());

        assertThat(contar("select count(*) from consultorio where email_contacto = ?", email)).isZero();
        assertThat(contar("select count(*) from usuario where email = ?", email)).isZero();
        assertThat(contar("select count(*) from notificacion where destinatario = ?", email)).isZero();
        assertThat(contar("select count(*) from token_cuenta t join usuario u on u.id = t.usuario_id where u.email = ?", email))
                .isZero();
        assertThat(contar("select count(*) from sillon s join consultorio c on c.id = s.consultorio_id where c.email_contacto = ?", email))
                .isZero();
        assertThat(contar("select count(*) from prestacion p join consultorio c on c.id = p.consultorio_id where c.email_contacto = ?", email))
                .isZero();
        assertThat(contar("select count(*) from horario_atencion h join consultorio c on c.id = h.consultorio_id where c.email_contacto = ?", email))
                .isZero();
    }
}
