package ar.turnos.e2e;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import jakarta.servlet.http.Cookie;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import ar.turnos.shared.AbstractIntegrationTest;
import ar.turnos.shared.MailpitClient;
import ar.turnos.shared.tick.TickRunner;
import ar.turnos.turnos.TurnosTestConfig;
import ar.turnos.turnos.TurnosTestConfig.RelojDePrueba;

/**
 * Ensayo general automatizado (C-24, design D1 a D3): recorre el flujo principal de punta a punta por la API HTTP real,
 * encadenando la salida de cada módulo como entrada del siguiente. Los tokens se leen de los emails entregados a Mailpit,
 * nunca de la base, y el tick se ejecuta a mano con el reloj fijo.
 *
 * <p>Pasos: registro, verificación, login, configuración, inscripción en lista de espera, reserva online, cancelación por
 * el paciente, oferta aceptada, asistencia y reporte. Datos ficticios con dominio {@code example.test}.
 */
@Import(TurnosTestConfig.class)
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "app.auth.limite-tasa.capacidad=100000",
        "app.public.limite-tasa.reservas.capacidad=100000",
        "app.public.limite-tasa.consultas.capacidad=100000",
        "app.public.limite-tasa.inscripciones.capacidad=100000" })
class FlujoPrincipalE2EIntegrationTest extends AbstractIntegrationTest {

    /** Lunes 2026-12-07 a las 09:00 en Buenos Aires. */
    static final Instant AHORA = Instant.parse("2026-12-07T12:00:00Z");
    /** Miércoles: a más de 24 h de AHORA, dentro del horario por defecto (lunes a viernes, 9 a 18). */
    static final LocalDate DIA_TURNO = LocalDate.parse("2026-12-09");
    static final String CLAVE = "clave-ficticia-e2e-123";

    private static final Pattern TOKEN_VERIFICACION = Pattern.compile("/verificar-email\\?token=([A-Za-z0-9_-]+)");
    private static final Pattern TOKEN_GESTION = Pattern.compile("/t/([A-Za-z0-9_-]+)");
    private static final Pattern TOKEN_OFERTA = Pattern.compile("/o/([A-Za-z0-9_-]+)");

    @Autowired
    MockMvc mvc;
    @Autowired
    MailpitClient mailpit;
    @Autowired
    TickRunner tick;
    @Autowired
    RelojDePrueba reloj;

    private final JsonMapper json = JsonMapper.builder().build();
    private final String sufijo = UUID.randomUUID().toString().substring(0, 8);
    private Cookie sesion;

    @BeforeEach
    void preparar() {
        reloj.fijar(AHORA);
        mailpit.vaciar();
    }

    @AfterEach
    void liberarReloj() {
        reloj.liberar();
    }

    @Test
    void flujoPrincipalDePuntaAPunta() throws Exception {
        String odontologo = "odontologa." + sufijo + "@example.test";
        String paciente = "paciente." + sufijo + "@example.test";
        String enEspera = "espera." + sufijo + "@example.test";

        String slug = altaYConfiguracion(odontologo);
        UUID consulta = prestacion(slug, "Consulta");

        inscribirEnListaDeEspera(slug, consulta, enEspera);
        OffsetDateTime inicio = reservarPrimerHorario(slug, consulta, paciente);

        String tokenGestion = token(paciente, "Tu turno está confirmado", TOKEN_GESTION);
        cancelarComoPaciente(tokenGestion);

        UUID turnoReasignado = aceptarOferta(token(enEspera, "Se liberó un turno para vos", TOKEN_OFERTA), inicio);
        verificarAgendaYListaDeEspera(turnoReasignado);

        registrarAsistenciaYVerificarReporte(turnoReasignado, inicio);
    }

    // --- Tramo 1: alta y configuración (tarea 2.2) ---

    private String altaYConfiguracion(String email) throws Exception {
        mvc.perform(json(post("/api/auth/registro"), """
                {"nombreConsultorio":"Consultorio Demo %s","nombre":"Ana Ficticia","email":"%s","password":"%s"}
                """.formatted(sufijo, email, CLAVE))).andExpect(status().is2xxSuccessful());

        tick.ejecutar();
        mvc.perform(json(post("/api/auth/verificar-email"),
                "{\"token\":\"" + token(email, "Confirmá tu email", TOKEN_VERIFICACION) + "\"}"))
                .andExpect(status().isOk());

        var login = mvc.perform(json(post("/api/auth/login"),
                "{\"email\":\"" + email + "\",\"password\":\"" + CLAVE + "\"}")).andExpect(status().isOk()).andReturn();
        sesion = login.getResponse().getCookie("SESSION");
        assertThat(sesion).as("cookie de sesión del login").isNotNull();
        JsonNode usuario = leer(login.getResponse().getContentAsString());
        assertThat(usuario.get("emailVerificado").asBoolean()).isTrue();
        assertThat(usuario.get("consultorio").get("estado").asString()).isEqualTo("ACTIVO");

        String slug = "demo-" + sufijo;
        mvc.perform(json(put("/api/consultorio").cookie(sesion), """
                {"nombre":"Consultorio Demo %s","slug":"%s","emailContacto":"%s","telefono":"011 5555-0000",
                 "direccion":"Calle Ficticia 123","anticipacionMinimaReservaMin":60,"horizonteReservaDias":60,
                 "horasRecordatorio":25}
                """.formatted(sufijo, slug, email))).andExpect(status().isOk());

        JsonNode publico = leer(mvc.perform(get("/api/public/c/" + slug)).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsString());
        assertThat(publico.toString()).contains("Consultorio Demo " + sufijo);
        return slug;
    }

    private UUID prestacion(String slug, String nombre) throws Exception {
        JsonNode lista = leer(mvc.perform(get("/api/public/c/" + slug + "/prestaciones")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        for (JsonNode p : lista) {
            if (nombre.equals(p.get("nombre").asString())) {
                return UUID.fromString(p.get("id").asString());
            }
        }
        throw new AssertionError("No está la prestación " + nombre + " en " + lista);
    }

    // --- Tramo 2: lista de espera y reserva online (tarea 2.3) ---

    private void inscribirEnListaDeEspera(String slug, UUID consulta, String email) throws Exception {
        mvc.perform(json(post("/api/public/c/" + slug + "/lista-espera"), """
                {"prestacionId":"%s","fechaDesde":"2026-12-07","fechaHasta":"2026-12-20","nombre":"Bruno",
                 "apellido":"Esperanza","dni":"%s","email":"%s","telefono":"011 5555-0001"}
                """.formatted(consulta, dni(1), email))).andExpect(status().isCreated());
    }

    private OffsetDateTime reservarPrimerHorario(String slug, UUID consulta, String email) throws Exception {
        JsonNode horarios = leer(mvc.perform(get("/api/public/c/" + slug + "/disponibilidad")
                .param("prestacion", consulta.toString()).param("desde", DIA_TURNO.toString())
                .param("hasta", DIA_TURNO.toString())).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString());
        assertThat(horarios).as("horarios libres del %s", DIA_TURNO).isNotEmpty();
        OffsetDateTime inicio = OffsetDateTime.parse(horarios.get(0).asString());

        JsonNode reserva = leer(mvc.perform(json(post("/api/public/c/" + slug + "/reservas"), """
                {"prestacionId":"%s","inicio":"%s","nombre":"Carla","apellido":"Prueba","dni":"%s","email":"%s",
                 "telefono":"011 5555-0002"}
                """.formatted(consulta, inicio, dni(2), email))).andExpect(status().isCreated()).andReturn()
                .getResponse().getContentAsString());
        assertThat(OffsetDateTime.parse(reserva.get("inicio").asString()).toInstant()).isEqualTo(inicio.toInstant());

        tick.ejecutar(); // el outbox entrega la confirmación (y la de la inscripción)
        return inicio;
    }

    // --- Tramo 3: cancelación y oferta a la lista de espera (tarea 2.4) ---

    private void cancelarComoPaciente(String tokenGestion) throws Exception {
        JsonNode turno = leer(mvc.perform(post("/api/public/turnos/" + tokenGestion + "/cancelar").with(csrf()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(turno.get("estado").asString()).isEqualTo("CANCELADO");
        tick.ejecutar(); // el listener ya creó la oferta al confirmar la cancelación; el tick la entrega
    }

    private UUID aceptarOferta(String tokenOferta, OffsetDateTime inicio) throws Exception {
        mvc.perform(get("/api/public/ofertas/" + tokenOferta)).andExpect(status().isOk());
        JsonNode aceptacion = leer(mvc.perform(post("/api/public/ofertas/" + tokenOferta + "/aceptar").with(csrf()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(OffsetDateTime.parse(aceptacion.get("inicio").asString()).toInstant()).isEqualTo(inicio.toInstant());
        return UUID.fromString(aceptacion.get("turnoId").asString());
    }

    private void verificarAgendaYListaDeEspera(UUID turnoReasignado) throws Exception {
        JsonNode turno = turnoDeAgenda(turnoReasignado);
        assertThat(turno.get("estado").asString()).isEqualTo("CONFIRMADO");
        assertThat(turno.get("origen").asString()).isEqualTo("LISTA_ESPERA");
        assertThat(turno.get("pacienteApellido").asString()).isEqualTo("Esperanza");

        // La inscripción quedó ASIGNADA (el panel solo lista las activas) y la oferta, TOMADA con el turno asignado.
        JsonNode panel = leer(mvc.perform(get("/api/lista-espera").cookie(sesion)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertThat(panel.get("inscripciones")).isEmpty();
        assertThat(panel.get("ofertas")).singleElement().satisfies(o -> {
            assertThat(o.get("estado").asString()).isEqualTo("TOMADA");
            assertThat(o.get("turnoAsignadoId").asString()).isEqualTo(turnoReasignado.toString());
        });

        tick.ejecutar();
        assertThat(asuntos("espera." + sufijo + "@example.test")).anyMatch(a -> a.contains("Tu turno está confirmado"));
    }

    // --- Tramo 4: asistencia y reporte (tarea 2.5) ---

    private void registrarAsistenciaYVerificarReporte(UUID turno, OffsetDateTime inicio) throws Exception {
        reloj.fijar(inicio.toInstant().plusSeconds(40 * 60));
        mvc.perform(json(patch("/api/turnos/" + turno + "/estado").cookie(sesion), "{\"estado\":\"ATENDIDO\"}"))
                .andExpect(status().isOk());
        assertThat(turnoDeAgenda(turno).get("estado").asString()).isEqualTo("ATENDIDO");

        JsonNode reporte = leer(mvc.perform(get("/api/reportes/ausentismo").cookie(sesion)
                .param("desde", DIA_TURNO.toString()).param("hasta", DIA_TURNO.toString())).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertThat(reporte.get("atendidos").asLong()).isEqualTo(1);
        assertThat(reporte.get("ausentes").asLong()).isZero();
        assertThat(reporte.get("tasaAusentismo").asDouble()).isZero();
        assertThat(reporte.get("cancelados").get("paciente").asLong()).isEqualTo(1);
        assertThat(reporte.get("liberados").asLong()).isEqualTo(1);
        assertThat(reporte.get("reasignados").asLong()).isEqualTo(1);
    }

    // --- Helpers ---

    private JsonNode turnoDeAgenda(UUID id) throws Exception {
        JsonNode agenda = leer(mvc.perform(get("/api/agenda").cookie(sesion).param("desde", DIA_TURNO.toString())
                .param("hasta", DIA_TURNO.toString())).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString());
        for (JsonNode t : agenda) {
            if (id.toString().equals(t.get("id").asString())) {
                return t;
            }
        }
        throw new AssertionError("El turno " + id + " no está en la agenda: " + agenda);
    }

    /** Token del último email con ese asunto entregado a ese destinatario, leído del link del cuerpo de texto. */
    private String token(String destinatario, String asunto, Pattern patron) {
        List<JsonNode> mensajes = mailpit.mensajes().stream()
                .filter(m -> para(m, destinatario) && m.get("Subject").asString().contains(asunto)).toList();
        assertThat(mensajes).as("email '%s' para %s", asunto, destinatario).isNotEmpty();
        Matcher m = patron.matcher(mensajes.get(0).get("Text").asString());
        assertThat(m.find()).as("link con token en '%s'", asunto).isTrue();
        return m.group(1);
    }

    private List<String> asuntos(String destinatario) {
        return mailpit.mensajes().stream().filter(m -> para(m, destinatario)).map(m -> m.get("Subject").asString())
                .toList();
    }

    private static boolean para(JsonNode mensaje, String destinatario) {
        for (JsonNode to : mensaje.get("To")) {
            if (destinatario.equalsIgnoreCase(to.get("Address").asString())) {
                return true;
            }
        }
        return false;
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder req, String cuerpo) {
        return req.with(csrf()).contentType(MediaType.APPLICATION_JSON).content(cuerpo);
    }

    private JsonNode leer(String cuerpo) {
        return json.readTree(cuerpo);
    }

    /** DNI ficticio único por ejecución (7 u 8 dígitos). */
    private String dni(int n) {
        return String.valueOf(40_000_000 + Math.floorMod(sufijo.hashCode(), 9_000_000) + n);
    }
}
