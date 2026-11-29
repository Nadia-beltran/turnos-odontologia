package ar.turnos.listaespera;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import ar.turnos.auth.Rol;
import ar.turnos.auth.UsuarioSesion;
import ar.turnos.shared.tenancy.AbstractTenantIsolationTest;
import ar.turnos.turnos.TurnosTestConfig;
import ar.turnos.turnos.TurnosTestConfig.RelojDePrueba;

/**
 * Base de los tests de lista de espera: dos consultorios ficticios con sillón, prestación {@code Consulta} de 30 minutos y un
 * paciente cada uno, todo por JDBC, con reloj fijo el 2026-12-01 a las 12:00Z (09:00 en Buenos Aires).
 */
@Import(TurnosTestConfig.class)
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "app.public.limite-tasa.reservas.capacidad=100000",
        "app.public.limite-tasa.consultas.capacidad=100000",
        "app.public.limite-tasa.inscripciones.capacidad=100000" })
public abstract class AbstractListaEsperaTest extends AbstractTenantIsolationTest {

    public static final Instant AHORA = Instant.parse("2026-12-01T12:00:00Z");

    /** Datos de un consultorio de prueba. */
    public record Clinica(UUID consultorio, UUID sillon, UUID consulta, UUID paciente) {
    }

    @Autowired
    protected RelojDePrueba reloj;

    @Autowired
    protected MockMvc mvc;

    protected Clinica a;
    protected Clinica b;

    @BeforeEach
    void prepararClinicas() {
        reloj.fijar(AHORA);
        a = clinica(consultorioA());
        b = clinica(consultorioB());
    }

    @AfterEach
    void liberarReloj() {
        reloj.liberar();
    }

    protected Clinica clinica(UUID consultorio) {
        UUID sillon = UUID.randomUUID();
        jdbc.update("insert into sillon (id, consultorio_id) values (?, ?)", sillon, consultorio);
        return new Clinica(consultorio, sillon, prestacion(consultorio, "Consulta", 30), paciente(consultorio, dniNuevo()));
    }

    private static final java.util.concurrent.atomic.AtomicInteger SECUENCIA = new java.util.concurrent.atomic.AtomicInteger(30_000_000);

    protected String dniNuevo() {
        return String.valueOf(SECUENCIA.incrementAndGet());
    }

    protected UUID prestacion(UUID consultorio, String nombre, int minutos) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into prestacion (id, consultorio_id, nombre, duracion_min) values (?, ?, ?, ?)", id, consultorio,
                nombre, minutos);
        return id;
    }

    protected UUID paciente(UUID consultorio, String dni) {
        return paciente(consultorio, dni, "Ficticio");
    }

    protected UUID paciente(UUID consultorio, String dni, String apellido) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into paciente (id, consultorio_id, dni, nombre, apellido, email, telefono) values (?, ?, ?, 'Paciente', ?, ?, '+54 11 0000-0001')",
                id, consultorio, dni, apellido, "paciente." + dni + "@example.com");
        return id;
    }

    /** Turno insertado por SQL (sin token ni email), de 30 minutos. */
    protected UUID turno(Clinica c, UUID paciente, Instant inicio, String estado, boolean sobreturno) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into turno (id, consultorio_id, sillon_id, paciente_id, prestacion_id, inicio, fin, estado, origen, es_sobreturno) "
                + "values (?, ?, ?, ?, ?, ?, ?, ?, 'CONSULTORIO', ?)",
                id, c.consultorio(), c.sillon(), paciente, c.consulta(), Timestamp.from(inicio),
                Timestamp.from(inicio.plusSeconds(1800)), estado, sobreturno);
        return id;
    }

    protected UUID inscripcion(UUID consultorio, UUID paciente, UUID prestacion, String desde, String hasta, String estado,
            Instant creada) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into inscripcion_espera (id, consultorio_id, paciente_id, prestacion_id, fecha_desde, fecha_hasta, estado, token_baja_hash, created_at) "
                + "values (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                id, consultorio, paciente, prestacion, LocalDate.parse(desde), LocalDate.parse(hasta), estado, hash(id),
                Timestamp.from(creada));
        return id;
    }

    protected UUID inscripcion(UUID consultorio, UUID paciente, String desde, String hasta) {
        return inscripcion(consultorio, paciente, null, desde, hasta, "ACTIVA", AHORA);
    }

    /** Oferta insertada por SQL: horario de 30 minutos del turno liberado dado. */
    protected UUID oferta(Clinica c, UUID turnoLiberado, Instant inicio, String estado, Instant expira) {
        UUID id = UUID.randomUUID();
        UUID asignado = "TOMADA".equals(estado) ? turno(c, c.paciente(), inicio.plusSeconds(86_400), "CONFIRMADO", false) : null;
        jdbc.update("insert into oferta_hueco (id, consultorio_id, sillon_id, turno_liberado_id, prestacion_id, inicio, fin, estado, turno_asignado_id, expira_at) "
                + "values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                id, c.consultorio(), c.sillon(), turnoLiberado, c.consulta(), Timestamp.from(inicio),
                Timestamp.from(inicio.plusSeconds(1800)), estado, asignado, Timestamp.from(expira));
        return id;
    }

    protected UUID envio(UUID consultorio, UUID oferta, UUID inscripcion) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into oferta_envio (id, consultorio_id, oferta_id, inscripcion_id, token_hash, enviado_at) values (?, ?, ?, ?, ?, now())",
                id, consultorio, oferta, inscripcion, hash(id));
        return id;
    }

    /** Hash de 64 caracteres único por id (el valor no importa en estos tests). */
    protected static String hash(UUID id) {
        return ar.turnos.auth.TokenCuentaService.hash(id.toString());
    }

    protected static Instant z(String dia, String hora) {
        return Instant.parse(dia + "T" + hora + ":00Z");
    }

    protected String slug(UUID consultorio) {
        return jdbc.queryForObject("select slug from consultorio where id = ?", String.class, consultorio);
    }

    protected int contar(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    protected int auditorias(String accion, UUID entidadId) {
        return contar("select count(*) from auditoria where accion = ? and entidad_id = ?", accion, entidadId);
    }

    /** Sesión simulada de un usuario real del consultorio (la auditoría referencia al actor), con CSRF para GET y escrituras. */
    protected RequestPostProcessor como(UUID consultorio, Rol rol) {
        UUID id = UUID.randomUUID();
        String email = "usuario." + id.toString().substring(0, 8) + "@example.com";
        jdbc.update("insert into usuario (id, consultorio_id, email, password_hash, nombre, rol, email_verificado, activo) values (?, ?, ?, 'no-se-usa', 'Ana Ficticia', ?, true, true)",
                id, rol == Rol.ADMIN_SAAS ? null : consultorio, email, rol.name());
        UsuarioSesion u = new UsuarioSesion(id, consultorio, rol, email);
        var token = UsernamePasswordAuthenticationToken.authenticated(u, null, List.of(new SimpleGrantedAuthority("ROLE_" + rol.name())));
        return request -> csrf().postProcessRequest(authentication(token).postProcessRequest(request));
    }

    /** Token de baja del último email {@code INSCRIPCION_ESPERA} del consultorio (el payload lo guarda en claro). */
    protected String tokenBajaDelEmail(UUID consultorio) {
        String link = jdbc.queryForObject("select payload->>'linkBaja' from notificacion where consultorio_id = ? and tipo = 'INSCRIPCION_ESPERA' order by created_at desc limit 1",
                String.class, consultorio);
        return link.substring(link.lastIndexOf('/') + 1);
    }

    /** Envío con un token conocido (el hash es el que guarda la base). */
    protected UUID envioConToken(UUID consultorio, UUID oferta, UUID inscripcion, String token) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into oferta_envio (id, consultorio_id, oferta_id, inscripcion_id, token_hash, enviado_at) values (?, ?, ?, ?, ?, now())",
                id, consultorio, oferta, inscripcion, ar.turnos.auth.TokenCuentaService.hash(token));
        return id;
    }
}
