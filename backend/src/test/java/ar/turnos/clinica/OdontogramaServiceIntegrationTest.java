package ar.turnos.clinica;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import ar.turnos.pacientes.PacienteNoEncontradoException;

/** Spec dental-chart: registro, estado vigente, historial y correcciones. */
class OdontogramaServiceIntegrationTest extends AbstractClinicaTest {

    @Autowired
    OdontogramaService service;

    private OdontogramaRegistro registrar(int pieza, CaraDental cara, EstadoPieza estado, UUID reemplaza) {
        return como(a, () -> service.registrar(a.paciente(), pieza, cara, estado, SituacionPieza.EXISTENTE, NOTA, reemplaza));
    }

    private int auditoriasDe(String accion) {
        return jdbc.queryForObject("select count(*) from auditoria where accion = ? and consultorio_id = ?", Integer.class,
                accion, consultorioA());
    }

    @Test
    void registroCompletoConAutorYFechaDelServidor() {
        reloj.fijar(z("13:00"));
        OdontogramaRegistro r = registrar(16, CaraDental.OCLUSAL, EstadoPieza.CARIES, null);
        assertThat(r.getRegistradoPor()).isEqualTo(a.odontologo());
        assertThat(r.getRegistradoAt()).isEqualTo(z("13:00"));
        assertThat(r.getConsultorioId()).isEqualTo(consultorioA());
        assertThat(auditorias("ODONTOGRAMA_REGISTRO", r.getId())).isEqualTo(1);
        // datos mínimos: pieza y cara, nunca estado ni nota (design D9)
        String datos = jdbc.queryForObject("select datos::text from auditoria where accion = 'ODONTOGRAMA_REGISTRO' and entidad_id = ?",
                String.class, r.getId());
        assertThat(datos).contains("16", "OCLUSAL").doesNotContain("CARIES").doesNotContain(NOTA);
    }

    @Test
    void elVigenteEsElUltimoRegistroDeLaMismaCara() {
        reloj.fijar(z("13:00"));
        registrar(16, CaraDental.OCLUSAL, EstadoPieza.CARIES, null);
        reloj.fijar(z("14:00"));
        registrar(16, CaraDental.OCLUSAL, EstadoPieza.OBTURADO, null);
        List<OdontogramaRegistro> vigente = como(a, () -> service.vigente(a.paciente()));
        assertThat(vigente).hasSize(1);
        assertThat(vigente.get(0).getEstado()).isEqualTo(EstadoPieza.OBTURADO);
    }

    @Test
    void lasCarasSonIndependientes() {
        reloj.fijar(z("13:00"));
        registrar(16, CaraDental.OCLUSAL, EstadoPieza.CARIES, null);
        reloj.fijar(z("14:00"));
        registrar(16, CaraDental.MESIAL, EstadoPieza.SANO, null);
        assertThat(como(a, () -> service.vigente(a.paciente()))).extracting(OdontogramaRegistro::getCara)
                .containsExactlyInAnyOrder(CaraDental.OCLUSAL, CaraDental.MESIAL);
    }

    @Test
    void sinRegistrosNoHayEstadoPorDefecto() {
        assertThat(como(a, () -> service.vigente(a.paciente()))).isEmpty();
        assertThat(como(a, () -> service.historial(a.paciente(), 26))).isEmpty();
    }

    @Test
    void elHistorialMuestraTodoConUnaCorreccion() {
        reloj.fijar(z("13:00"));
        OdontogramaRegistro original = registrar(16, CaraDental.OCLUSAL, EstadoPieza.CARIES, null);
        reloj.fijar(z("14:00"));
        OdontogramaRegistro correccion = registrar(16, CaraDental.OCLUSAL, EstadoPieza.OBTURADO, original.getId());
        List<OdontogramaRegistro> historial = como(a, () -> service.historial(a.paciente(), 16));
        assertThat(historial).extracting(OdontogramaRegistro::getId).containsExactly(original.getId(), correccion.getId());
        assertThat(correccion.getReemplazaId()).isEqualTo(original.getId());
        assertThat(jdbc.queryForObject("select estado from odontograma_registro where id = ?", String.class, original.getId()))
                .isEqualTo("CARIES");
    }

    @Test
    void correccionDeOtraPiezaOCaraSeRechaza() {
        OdontogramaRegistro original = registrar(16, CaraDental.OCLUSAL, EstadoPieza.CARIES, null);
        assertThatThrownBy(() -> registrar(17, CaraDental.OCLUSAL, EstadoPieza.SANO, original.getId()))
                .isInstanceOf(ClinicaDatosInvalidosException.class);
        assertThatThrownBy(() -> registrar(16, CaraDental.MESIAL, EstadoPieza.SANO, original.getId()))
                .isInstanceOf(ClinicaDatosInvalidosException.class);
    }

    @Test
    void registroYaCorregidoDaConflicto() {
        OdontogramaRegistro original = registrar(16, CaraDental.OCLUSAL, EstadoPieza.CARIES, null);
        registrar(16, CaraDental.OCLUSAL, EstadoPieza.OBTURADO, original.getId());
        assertThatThrownBy(() -> registrar(16, CaraDental.OCLUSAL, EstadoPieza.SANO, original.getId()))
                .isInstanceOf(CorreccionYaExisteException.class);
    }

    @Test
    void referenciaInexistenteSeRechaza() {
        assertThatThrownBy(() -> registrar(16, CaraDental.OCLUSAL, EstadoPieza.SANO, UUID.randomUUID()))
                .isInstanceOf(ClinicaDatosInvalidosException.class);
    }

    @Test
    void altaRechazadaNoDejaAuditoria() {
        int antes = auditoriasDe("ODONTOGRAMA_REGISTRO");
        assertThatThrownBy(() -> registrar(19, CaraDental.OCLUSAL, EstadoPieza.SANO, null))
                .isInstanceOf(PiezaFdiInvalidaException.class);
        assertThatThrownBy(() -> como(a, () -> service.registrar(UUID.randomUUID(), 16, CaraDental.OCLUSAL,
                EstadoPieza.SANO, SituacionPieza.EXISTENTE, null, null))).isInstanceOf(PacienteNoEncontradoException.class);
        assertThat(auditoriasDe("ODONTOGRAMA_REGISTRO")).isEqualTo(antes);
    }

    @Test
    void cadaLecturaAudita() {
        int antes = auditoriasDe("FICHA_LEIDA");
        como(a, () -> service.vigente(a.paciente()));
        como(a, () -> service.historial(a.paciente(), 16));
        assertThat(auditoriasDe("FICHA_LEIDA")).isEqualTo(antes + 2);
        assertThat(jdbc.queryForObject("select datos->>'seccion' from auditoria where accion = 'FICHA_LEIDA' and entidad_id = ? limit 1",
                String.class, a.paciente())).isEqualTo("ODONTOGRAMA");
    }
}
