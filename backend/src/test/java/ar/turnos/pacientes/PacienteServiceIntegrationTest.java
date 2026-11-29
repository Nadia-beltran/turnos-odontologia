package ar.turnos.pacientes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import ar.turnos.shared.tenancy.AbstractTenantIsolationTest;
import ar.turnos.shared.tenancy.TenantContext;
import jakarta.persistence.OptimisticLockException;

/** Spec patient-registry: DNI normalizado, único por consultorio, contacto, auditoría y logs limpios. */
@ExtendWith(OutputCaptureExtension.class)
class PacienteServiceIntegrationTest extends AbstractTenantIsolationTest {

    @Autowired
    PacienteService service;

    private Paciente alta(UUID consultorio, String dni) {
        return TenantContext.ejecutarCon(consultorio, () -> service.alta(dni, "Paciente", "Ficticio",
                "paciente.ficticio@example.com", "+54 11 0000-0000", null));
    }

    private int pacientes(UUID consultorio) {
        return jdbc.queryForObject("select count(*) from paciente where consultorio_id = ?", Integer.class, consultorio);
    }

    private int auditorias(String accion, UUID entidadId) {
        return jdbc.queryForObject("select count(*) from auditoria where accion = ? and entidad_id = ?", Integer.class,
                accion, entidadId);
    }

    @Test
    void dniConPuntosSeGuardaNormalizadoYAudita() {
        Paciente p = alta(consultorioA(), "11.111.111");
        assertThat(jdbc.queryForObject("select dni from paciente where id = ?", String.class, p.getId())).isEqualTo("11111111");
        assertThat(jdbc.queryForObject("select consultorio_id from auditoria where accion = 'PACIENTE_CREADO' and entidad_id = ?",
                UUID.class, p.getId())).isEqualTo(consultorioA());
        assertThat(jdbc.queryForObject("select entidad from auditoria where accion = 'PACIENTE_CREADO' and entidad_id = ?",
                String.class, p.getId())).isEqualTo("paciente");
    }

    @Test
    void altaCompletaSinFechaDeNacimiento() {
        Paciente p = alta(consultorioA(), "33333333");
        var fila = jdbc.queryForMap("select nombre, apellido, email, telefono, fecha_nacimiento from paciente where id = ?", p.getId());
        assertThat(fila).containsEntry("nombre", "Paciente").containsEntry("apellido", "Ficticio")
                .containsEntry("email", "paciente.ficticio@example.com").containsEntry("telefono", "+54 11 0000-0000")
                .containsEntry("fecha_nacimiento", null);
    }

    @Test
    void sinTelefonoSeRechazaSinGuardarNada() {
        assertThatThrownBy(() -> TenantContext.ejecutarCon(consultorioA(),
                () -> service.alta("66666666", "Paciente", "Ficticio", "paciente@example.com", null, null)))
                .isInstanceOf(jakarta.validation.ConstraintViolationException.class);
        assertThat(pacientes(consultorioA())).isZero();
    }

    @Test
    void dniInvalidoSeRechazaSinGuardarNada() {
        assertThatThrownBy(() -> alta(consultorioA(), "123456")).isInstanceOf(DniInvalidoException.class);
        assertThat(pacientes(consultorioA())).isZero();
    }

    @Test
    void largosLimiteDelDni() {
        alta(consultorioA(), "1000000");
        alta(consultorioA(), "100000000");
        assertThatThrownBy(() -> alta(consultorioA(), "1000000000")).isInstanceOf(DniInvalidoException.class);
        assertThat(pacientes(consultorioA())).isEqualTo(2);
    }

    @Test
    void dniDuplicadoSeRechazaSinCambiosNiAuditoria() {
        Paciente existente = alta(consultorioA(), "22222222");
        int auditoriasAntes = jdbc.queryForObject("select count(*) from auditoria where accion = 'PACIENTE_CREADO' and consultorio_id = ?",
                Integer.class, consultorioA());

        assertThatThrownBy(() -> alta(consultorioA(), "22.222.222")).isInstanceOf(DniDuplicadoException.class);

        assertThat(pacientes(consultorioA())).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from auditoria where accion = 'PACIENTE_CREADO' and consultorio_id = ?",
                Integer.class, consultorioA())).isEqualTo(auditoriasAntes);
        assertThat(auditorias("PACIENTE_CREADO", existente.getId())).isEqualTo(1);
    }

    @Test
    void mismoDniEnOtroConsultorio() {
        alta(consultorioA(), "22222222");
        alta(consultorioB(), "22222222");
        assertThat(pacientes(consultorioA())).isEqualTo(1);
        assertThat(pacientes(consultorioB())).isEqualTo(1);
    }

    @Test
    void modificacionGuardaLosValoresPreviosEnLaAuditoria() {
        Paciente p = alta(consultorioA(), "77777777");
        TenantContext.ejecutarCon(consultorioA(), () -> service.actualizarContacto(p.getId(), "Paciente", "Ficticio",
                "nuevo@example.com", "+54 11 0000-0001", LocalDate.of(2000, 1, 1)));

        assertThat(jdbc.queryForObject("select email from paciente where id = ?", String.class, p.getId())).isEqualTo("nuevo@example.com");
        assertThat(jdbc.queryForObject("select dni from paciente where id = ?", String.class, p.getId())).isEqualTo("77777777");
        assertThat(jdbc.queryForObject("select datos->>'telefono' from auditoria where accion = 'PACIENTE_ACTUALIZADO' and entidad_id = ?",
                String.class, p.getId())).isEqualTo("+54 11 0000-0000");
        assertThat(jdbc.queryForObject("select datos->>'email' from auditoria where accion = 'PACIENTE_ACTUALIZADO' and entidad_id = ?",
                String.class, p.getId())).isEqualTo("paciente.ficticio@example.com");
    }

    @Test
    void buscarPorDniNormaliza() {
        Paciente p = alta(consultorioA(), "88888888");
        assertThat(TenantContext.ejecutarCon(consultorioA(), () -> service.buscarPorDni("88.888.888")))
                .get().extracting(Paciente::getId).isEqualTo(p.getId());
    }

    @Test
    void modificacionesConcurrentesLaSegundaFalla() {
        Paciente creado = alta(consultorioA(), "99999999");
        // Dos operaciones que leyeron la misma versión (entidades separadas, ya sin sesión).
        Paciente primera = comoConsultorio(consultorioA(), () -> em.find(Paciente.class, creado.getId()));
        Paciente segunda = comoConsultorio(consultorioA(), () -> em.find(Paciente.class, creado.getId()));
        primera.actualizar("Paciente", "Ficticio", "paciente.ficticio@example.com", "+54 11 0000-0002", null);
        segunda.actualizar("Paciente", "Ficticio", "paciente.ficticio@example.com", "+54 11 0000-0003", null);

        comoConsultorio(consultorioA(), () -> em.merge(primera));
        assertThatThrownBy(() -> comoConsultorio(consultorioA(), () -> em.merge(segunda)))
                .isInstanceOfAny(ObjectOptimisticLockingFailureException.class, OptimisticLockException.class);

        assertThat(jdbc.queryForObject("select telefono from paciente where id = ?", String.class, creado.getId()))
                .isEqualTo("+54 11 0000-0002");
    }

    @Test
    void elLogNoContieneDniEmailNiTelefono(CapturedOutput salida) {
        Paciente p = alta(consultorioA(), "44444444");
        TenantContext.ejecutarCon(consultorioA(), () -> service.actualizarContacto(p.getId(), "Paciente", "Ficticio",
                "otro.email@example.com", "+54 11 0000-0004", null));

        assertThat(salida.getAll()).doesNotContain("44444444", "paciente.ficticio@example.com", "otro.email@example.com",
                "+54 11 0000-0000", "+54 11 0000-0004");
    }
}
