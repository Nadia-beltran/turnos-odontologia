package ar.turnos.pacientes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import ar.turnos.shared.tenancy.AbstractTenantIsolationTest;
import ar.turnos.shared.tenancy.BaseTenantEntity;
import ar.turnos.shared.tenancy.TenantContext;
import ar.turnos.shared.tenancy.TenantContextAusenteException;
import ar.turnos.shared.tenancy.TenantViolationException;

/** Spec patient-registry "Pacientes aislados por consultorio". */
class PacienteAislamientoIntegrationTest extends AbstractTenantIsolationTest {

    @Autowired
    PacienteService service;

    private UUID insertar(UUID consultorio, String dni) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into paciente (id, consultorio_id, dni, nombre, apellido, email, telefono) values (?, ?, ?, 'Paciente', 'Ficticio', 'paciente@example.com', '+54 11 0000-0001')",
                id, consultorio, dni);
        return id;
    }

    private List<Paciente> listar() {
        return em.createQuery("select p from Paciente p", Paciente.class).getResultList();
    }

    @Test
    void listadoPropio() {
        UUID a = insertar(consultorioA(), "11111111");
        UUID b = insertar(consultorioB(), "22222222");
        List<Paciente> vistos = comoConsultorio(consultorioA(), this::listar);
        assertThat(vistos).extracting(Paciente::getId).contains(a).doesNotContain(b);
        assertThat(vistos).allMatch(p -> consultorioA().equals(p.getConsultorioId()));
    }

    @Test
    void pacienteAjenoPorIdNoSeEncuentra() {
        UUID idB = insertar(consultorioB(), "33333333");
        assertThat(comoConsultorio(consultorioA(), () -> em.find(Paciente.class, idB))).isNull();
        assertThat(comoConsultorio(consultorioB(), () -> em.find(Paciente.class, idB))).isNotNull();
    }

    @Test
    void busquedaPorDniAjeno() {
        insertar(consultorioB(), "55555555");
        assertThat(TenantContext.ejecutarCon(consultorioA(), () -> service.buscarPorDni("55555555"))).isEmpty();
        assertThat(TenantContext.ejecutarCon(consultorioB(), () -> service.buscarPorDni("55555555"))).isPresent();
    }

    @Test
    void altaEnElContextoDeA() {
        Paciente p = TenantContext.ejecutarCon(consultorioA(),
                () -> service.alta("44444444", "Paciente", "Ficticio", "paciente@example.com", "+54 11 0000-0001", null));
        assertThat(jdbc.queryForObject("select consultorio_id from paciente where id = ?", UUID.class, p.getId()))
                .isEqualTo(consultorioA());
    }

    @Test
    void altaConConsultorioAjenoFalla() throws Exception {
        Paciente p = new Paciente("66666666", "Paciente", "Ficticio", "paciente@example.com", "+54 11 0000-0001", null);
        var campo = BaseTenantEntity.class.getDeclaredField("consultorioId");
        campo.setAccessible(true);
        campo.set(p, consultorioB());
        assertThatThrownBy(() -> comoConsultorio(consultorioA(), () -> {
            em.persist(p);
            em.flush();
            return null;
        })).isInstanceOf(TenantViolationException.class);
    }

    @Test
    void modificacionAjenaFallaComoPacienteInexistente() {
        UUID id = insertar(consultorioB(), "77777777");
        assertThatThrownBy(() -> TenantContext.ejecutarCon(consultorioA(), () -> service.actualizarContacto(id, "Otro",
                "Nombre", "x@example.com", "+54 11 0000-0009", null))).isInstanceOf(PacienteNoEncontradoException.class);
        assertThat(jdbc.queryForObject("select nombre from paciente where id = ?", String.class, id)).isEqualTo("Paciente");
    }

    @Test
    void modificacionDeUnaEntidadAjenaYaCargadaFalla() {
        UUID id = insertar(consultorioB(), "88888888");
        assertThatThrownBy(() -> comoConsultorio(consultorioB(), () -> {
            Paciente p = em.find(Paciente.class, id);
            TenantContext.ejecutarCon(consultorioA(), () -> {
                p.actualizar("Ajeno", "Ajeno", "a@example.com", "+54 11 0000-0009", null);
                em.flush();
            });
            return null;
        })).isInstanceOf(TenantViolationException.class);
    }

    @Test
    void consultaSinContextoFalla() {
        assertThatThrownBy(() -> tx.execute(status -> listar())).isInstanceOf(TenantContextAusenteException.class);
    }
}
