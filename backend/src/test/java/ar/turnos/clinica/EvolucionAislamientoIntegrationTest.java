package ar.turnos.clinica;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import ar.turnos.pacientes.PacienteNoEncontradoException;
import ar.turnos.shared.tenancy.BaseTenantEntity;
import ar.turnos.shared.tenancy.TenantContextAusenteException;
import ar.turnos.shared.tenancy.TenantViolationException;

/** Aislamiento de las evoluciones entre consultorios (handoff de C-04). */
class EvolucionAislamientoIntegrationTest extends AbstractClinicaTest {

    @Autowired
    EvolucionService service;

    private UUID insertar(Clinica c) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into evolucion_clinica (id, consultorio_id, paciente_id, texto, autor_id) values (?, ?, ?, ?, ?)",
                id, c.consultorio(), c.paciente(), TEXTO, c.odontologo());
        return id;
    }

    private List<EvolucionClinica> listar() {
        return em.createQuery("select e from EvolucionClinica e", EvolucionClinica.class).getResultList();
    }

    @Test
    void listadoPropio() {
        UUID ea = insertar(a);
        UUID eb = insertar(b);
        assertThat(comoConsultorio(consultorioA(), this::listar)).extracting(EvolucionClinica::getId)
                .contains(ea).doesNotContain(eb);
        assertThat(como(a, () -> service.listar(a.paciente()))).extracting(x -> x.evolucion().getId()).containsExactly(ea);
    }

    @Test
    void evolucionAjenaPorIdNoSeEncuentra() {
        UUID eb = insertar(b);
        assertThat(comoConsultorio(consultorioA(), () -> em.find(EvolucionClinica.class, eb))).isNull();
        assertThat(comoConsultorio(consultorioB(), () -> em.find(EvolucionClinica.class, eb))).isNotNull();
    }

    @Test
    void rectificacionQueReferenciaUnaEvolucionDeBFalla() {
        UUID eb = insertar(b);
        assertThatThrownBy(() -> como(a, () -> service.registrar(a.paciente(), TEXTO, null, eb)))
                .isInstanceOf(ClinicaDatosInvalidosException.class);
    }

    @Test
    void altaEnElContextoDeA() {
        EvolucionClinica e = como(a, () -> service.registrar(a.paciente(), TEXTO, null, null));
        assertThat(jdbc.queryForObject("select consultorio_id from evolucion_clinica where id = ?", UUID.class, e.getId()))
                .isEqualTo(consultorioA());
    }

    @Test
    void altaSobrePacienteDeBFalla() {
        assertThatThrownBy(() -> como(a, () -> service.registrar(b.paciente(), TEXTO, null, null)))
                .isInstanceOf(PacienteNoEncontradoException.class);
    }

    @Test
    void altaConConsultorioAjenoFalla() throws Exception {
        EvolucionClinica e = new EvolucionClinica(a.paciente(), null, TEXTO, a.odontologo(), Instant.now(), null);
        var campo = BaseTenantEntity.class.getDeclaredField("consultorioId");
        campo.setAccessible(true);
        campo.set(e, consultorioB());
        assertThatThrownBy(() -> comoConsultorio(consultorioA(), () -> {
            em.persist(e);
            em.flush();
            return null;
        })).isInstanceOf(TenantViolationException.class);
    }

    @Test
    void consultaSinContextoFalla() {
        assertThatThrownBy(() -> tx.execute(status -> listar())).isInstanceOf(TenantContextAusenteException.class);
    }
}
