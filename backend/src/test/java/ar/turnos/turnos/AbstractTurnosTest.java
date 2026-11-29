package ar.turnos.turnos;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

import ar.turnos.shared.tenancy.AbstractTenantIsolationTest;
import ar.turnos.shared.tenancy.TenantContext;
import ar.turnos.turnos.TurnosTestConfig.AvisosDePrueba;
import ar.turnos.turnos.TurnosTestConfig.RelojDePrueba;

/**
 * Base de los tests de turnos: dos consultorios ficticios con su sillón, la prestación {@code Consulta} de 30 minutos y un
 * paciente cada uno (se insertan por JDBC), más reloj fijable y oyente de avisos. Los instantes son del 2026-12-01 en UTC.
 */
@Import(TurnosTestConfig.class)
abstract class AbstractTurnosTest extends AbstractTenantIsolationTest {

    /** Datos de un consultorio de prueba. */
    record Clinica(UUID consultorio, UUID sillon, UUID consulta, UUID paciente) {
    }

    @Autowired
    protected TurnoService turnos;

    @Autowired
    protected TokenService tokens;

    @Autowired
    protected RelojDePrueba reloj;

    @Autowired
    protected AvisosDePrueba avisos;

    protected Clinica a;
    protected Clinica b;

    @BeforeEach
    void prepararClinicas() {
        reloj.liberar();
        avisos.recibidos().clear();
        a = clinica(consultorioA());
        b = clinica(consultorioB());
    }

    protected Clinica clinica(UUID consultorio) {
        UUID sillon = UUID.randomUUID();
        jdbc.update("insert into sillon (id, consultorio_id) values (?, ?)", sillon, consultorio);
        return new Clinica(consultorio, sillon, prestacion(consultorio, "Consulta", 30), paciente(consultorio, "11111111"));
    }

    protected UUID prestacion(UUID consultorio, String nombre, int minutos) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into prestacion (id, consultorio_id, nombre, duracion_min) values (?, ?, ?, ?)", id, consultorio,
                nombre, minutos);
        return id;
    }

    protected UUID paciente(UUID consultorio, String dni) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into paciente (id, consultorio_id, dni, nombre, apellido, email, telefono) values (?, ?, ?, 'Paciente', 'Ficticio', ?, '+54 11 0000-0001')",
                id, consultorio, dni, "paciente." + dni + "@example.com");
        return id;
    }

    protected static Instant z(String hora) {
        return Instant.parse("2026-12-01T" + hora + ":00Z");
    }

    /** Crea un turno de la clínica con la prestación {@code Consulta} y origen CONSULTORIO. */
    protected Turno crear(Clinica c, String horaInicio, boolean sobreturno) {
        return crear(c, c.paciente(), c.consulta(), z(horaInicio), sobreturno);
    }

    protected Turno crear(Clinica c, UUID paciente, UUID prestacion, Instant inicio, boolean sobreturno) {
        return TenantContext.ejecutarCon(c.consultorio(), () -> turnos.crear(paciente, prestacion, inicio, OrigenTurno.CONSULTORIO, sobreturno));
    }

    /** Desde C-12 el alta ya emite un token que no devuelve: lo revoca y emite otro para tenerlo en claro. */
    protected String tokenNuevo(Clinica c, UUID turno) {
        return TenantContext.ejecutarCon(c.consultorio(), () -> {
            tokens.revocar(turno);
            return tokens.emitir(turno);
        });
    }

    protected String estado(UUID turno) {
        return jdbc.queryForObject("select estado from turno where id = ?", String.class, turno);
    }

    protected int auditorias(String accion, UUID entidadId) {
        return jdbc.queryForObject("select count(*) from auditoria where accion = ? and entidad_id = ?", Integer.class, accion,
                entidadId);
    }

    protected int turnosDe(UUID consultorio) {
        return jdbc.queryForObject("select count(*) from turno where consultorio_id = ?", Integer.class, consultorio);
    }
}
