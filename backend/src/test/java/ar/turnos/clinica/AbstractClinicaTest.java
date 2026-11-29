package ar.turnos.clinica;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import ar.turnos.auth.Rol;
import ar.turnos.auth.UsuarioSesion;
import ar.turnos.shared.tenancy.AbstractTenantIsolationTest;
import ar.turnos.shared.tenancy.TenantContext;
import ar.turnos.turnos.TurnosTestConfig;
import ar.turnos.turnos.TurnosTestConfig.RelojDePrueba;

/**
 * Base de los tests de la ficha: dos consultorios ficticios, cada uno con un odontólogo y un paciente (JDBC), un reloj
 * fijable y la sesión simulada. Todos los datos son ficticios.
 */
@Import(TurnosTestConfig.class)
abstract class AbstractClinicaTest extends AbstractTenantIsolationTest {

    static final String TEXTO = "TEXTO-CLINICO-FICTICIO";
    static final String NOTA = "NOTA-FICTICIA";

    record Clinica(UUID consultorio, UUID odontologo, UUID paciente) {
    }

    @Autowired
    protected RelojDePrueba reloj;

    protected Clinica a;
    protected Clinica b;

    @BeforeEach
    void prepararClinicas() {
        reloj.liberar();
        a = clinica(consultorioA(), "11111111");
        b = clinica(consultorioB(), "22222222");
    }

    @AfterEach
    void limpiarSesion() {
        SecurityContextHolder.clearContext();
    }

    protected Clinica clinica(UUID consultorio, String dni) {
        UUID usuario = UUID.randomUUID();
        jdbc.update("insert into usuario (id, consultorio_id, email, password_hash, nombre, rol) values (?, ?, ?, 'x', 'Odontologo Ficticio', 'ODONTOLOGO')",
                usuario, consultorio, "odo-" + usuario + "@example.com");
        return new Clinica(consultorio, usuario, paciente(consultorio, dni));
    }

    protected UUID paciente(UUID consultorio, String dni) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into paciente (id, consultorio_id, dni, nombre, apellido, email, telefono) values (?, ?, ?, 'Paciente', 'Ficticio', ?, '+54 11 0000-0001')",
                id, consultorio, dni, "paciente." + dni + "@example.com");
        return id;
    }

    /** Ejecuta con el consultorio en el contexto y la sesión del odontólogo de esa clínica. */
    protected <T> T como(Clinica c, Supplier<T> bloque) {
        var sesion = new UsuarioSesion(c.odontologo(), c.consultorio(), Rol.ODONTOLOGO, "odo@example.com");
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(sesion, null,
                List.of(new SimpleGrantedAuthority("ROLE_ODONTOLOGO"))));
        return TenantContext.ejecutarCon(c.consultorio(), bloque::get);
    }

    protected static Instant z(String hora) {
        return Instant.parse("2026-12-01T" + hora + ":00Z");
    }

    protected int auditorias(String accion, UUID entidadId) {
        return jdbc.queryForObject("select count(*) from auditoria where accion = ? and entidad_id = ?", Integer.class,
                accion, entidadId);
    }
}
