package ar.turnos.clinica;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import ar.turnos.shared.tenancy.BaseTenantEntity;
import ar.turnos.shared.tenancy.TenantContextAusenteException;
import ar.turnos.shared.tenancy.TenantViolationException;

/** Aislamiento del odontograma entre consultorios (handoff de C-04). */
class OdontogramaAislamientoIntegrationTest extends AbstractClinicaTest {

    @Autowired
    OdontogramaService service;

    private UUID insertar(Clinica c, int pieza) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into odontograma_registro (id, consultorio_id, paciente_id, pieza, cara, estado, situacion, registrado_por) values (?, ?, ?, ?, 'OCLUSAL', 'CARIES', 'EXISTENTE', ?)",
                id, c.consultorio(), c.paciente(), pieza, c.odontologo());
        return id;
    }

    private List<OdontogramaRegistro> listar() {
        return em.createQuery("select r from OdontogramaRegistro r", OdontogramaRegistro.class).getResultList();
    }

    @Test
    void listadoPropio() {
        UUID ra = insertar(a, 16);
        UUID rb = insertar(b, 16);
        List<OdontogramaRegistro> vistos = comoConsultorio(consultorioA(), this::listar);
        assertThat(vistos).extracting(OdontogramaRegistro::getId).contains(ra).doesNotContain(rb);
        assertThat(como(a, () -> service.vigente(a.paciente()))).extracting(OdontogramaRegistro::getId)
                .containsExactly(ra);
    }

    @Test
    void registroAjenoPorIdNoSeEncuentra() {
        UUID rb = insertar(b, 16);
        assertThat(comoConsultorio(consultorioA(), () -> em.find(OdontogramaRegistro.class, rb))).isNull();
        assertThat(comoConsultorio(consultorioB(), () -> em.find(OdontogramaRegistro.class, rb))).isNotNull();
    }

    @Test
    void correccionQueReferenciaUnRegistroDeBFalla() {
        UUID rb = insertar(b, 16);
        assertThatThrownBy(() -> como(a, () -> service.registrar(a.paciente(), 16, CaraDental.OCLUSAL, EstadoPieza.SANO,
                SituacionPieza.EXISTENTE, null, rb))).isInstanceOf(ClinicaDatosInvalidosException.class);
        assertThat(jdbc.queryForObject("select count(*) from odontograma_registro where reemplaza_id = ?", Integer.class, rb))
                .isZero();
    }

    @Test
    void altaEnElContextoDeA() {
        OdontogramaRegistro r = como(a, () -> service.registrar(a.paciente(), 16, CaraDental.OCLUSAL, EstadoPieza.SANO,
                SituacionPieza.EXISTENTE, null, null));
        assertThat(jdbc.queryForObject("select consultorio_id from odontograma_registro where id = ?", UUID.class, r.getId()))
                .isEqualTo(consultorioA());
    }

    @Test
    void altaSobrePacienteDeBFalla() {
        assertThatThrownBy(() -> como(a, () -> service.registrar(b.paciente(), 16, CaraDental.OCLUSAL, EstadoPieza.SANO,
                SituacionPieza.EXISTENTE, null, null))).isInstanceOf(ar.turnos.pacientes.PacienteNoEncontradoException.class);
    }

    @Test
    void altaConConsultorioAjenoFalla() throws Exception {
        OdontogramaRegistro r = new OdontogramaRegistro(a.paciente(), new PiezaFdi(16), CaraDental.OCLUSAL,
                EstadoPieza.SANO, SituacionPieza.EXISTENTE, null, a.odontologo(), Instant.now(), null);
        var campo = BaseTenantEntity.class.getDeclaredField("consultorioId");
        campo.setAccessible(true);
        campo.set(r, consultorioB());
        assertThatThrownBy(() -> comoConsultorio(consultorioA(), () -> {
            em.persist(r);
            em.flush();
            return null;
        })).isInstanceOf(TenantViolationException.class);
    }

    @Test
    void consultaSinContextoFalla() {
        assertThatThrownBy(() -> tx.execute(status -> listar())).isInstanceOf(TenantContextAusenteException.class);
    }
}
