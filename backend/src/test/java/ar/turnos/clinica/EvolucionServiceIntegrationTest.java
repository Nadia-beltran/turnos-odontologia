package ar.turnos.clinica;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Spec clinical-notes: evoluciones, turno asociado y rectificaciones. */
class EvolucionServiceIntegrationTest extends AbstractClinicaTest {

    @Autowired
    EvolucionService service;

    private EvolucionClinica registrar(String texto, UUID turno, UUID rectifica) {
        return como(a, () -> service.registrar(a.paciente(), texto, turno, rectifica));
    }

    private UUID turno(Clinica c, UUID paciente, String inicio) {
        UUID sillon = UUID.randomUUID();
        jdbc.update("insert into sillon (id, consultorio_id) values (?, ?)", sillon, c.consultorio());
        UUID prestacion = UUID.randomUUID();
        jdbc.update("insert into prestacion (id, consultorio_id, nombre, duracion_min) values (?, ?, 'Consulta', 30)",
                prestacion, c.consultorio());
        UUID id = UUID.randomUUID();
        jdbc.update("insert into turno (id, consultorio_id, sillon_id, paciente_id, prestacion_id, inicio, fin, estado, origen) "
                + "values (?, ?, ?, ?, ?, ?::timestamptz, ?::timestamptz, 'RESERVADO', 'CONSULTORIO')",
                id, c.consultorio(), sillon, paciente, prestacion, inicio, inicio.replace(":00:00Z", ":30:00Z"));
        return id;
    }

    private int auditoriasA(String accion) {
        return jdbc.queryForObject("select count(*) from auditoria where accion = ? and consultorio_id = ?", Integer.class,
                accion, consultorioA());
    }

    @Test
    void altaConAutorYFechaDelServidor() {
        reloj.fijar(z("13:00"));
        EvolucionClinica e = registrar(TEXTO, null, null);
        assertThat(e.getAutorId()).isEqualTo(a.odontologo());
        assertThat(e.getCreatedAt()).isEqualTo(z("13:00"));
        assertThat(e.getTurnoId()).isNull();
        assertThat(auditorias("EVOLUCION_REGISTRO", e.getId())).isEqualTo(1);
    }

    @Test
    void laAuditoriaNoLlevaElTexto() {
        EvolucionClinica e = registrar(TEXTO, null, null);
        String datos = jdbc.queryForObject("select coalesce(datos::text, '') from auditoria where accion = 'EVOLUCION_REGISTRO' and entidad_id = ?",
                String.class, e.getId());
        assertThat(datos).doesNotContain(TEXTO);
    }

    @Test
    void textoEnBlancoOExcedidoSeRechaza() {
        assertThatThrownBy(() -> registrar("   ", null, null)).isInstanceOf(ClinicaDatosInvalidosException.class);
        assertThatThrownBy(() -> registrar("a".repeat(5001), null, null)).isInstanceOf(ClinicaDatosInvalidosException.class);
        registrar("a".repeat(5000), null, null);
    }

    @Test
    void turnoPropioSeAsocia() {
        UUID turno = turno(a, a.paciente(), "2026-12-01T13:00:00Z");
        assertThat(registrar(TEXTO, turno, null).getTurnoId()).isEqualTo(turno);
    }

    @Test
    void turnoDeOtroPacienteOInexistenteSeRechaza() {
        UUID otro = paciente(consultorioA(), "33333333");
        UUID turnoAjeno = turno(a, otro, "2026-12-01T14:00:00Z");
        assertThatThrownBy(() -> registrar(TEXTO, turnoAjeno, null)).isInstanceOf(ClinicaDatosInvalidosException.class);
        assertThatThrownBy(() -> registrar(TEXTO, UUID.randomUUID(), null)).isInstanceOf(ClinicaDatosInvalidosException.class);
    }

    @Test
    void rectificacionValidaYListadoConMarca() {
        reloj.fijar(z("13:00"));
        EvolucionClinica original = registrar(TEXTO, null, null);
        reloj.fijar(z("14:00"));
        EvolucionClinica rectificacion = registrar("TEXTO-RECTIFICADO-FICTICIO", null, original.getId());
        List<EvolucionConEstado> lista = como(a, () -> service.listar(a.paciente()));
        assertThat(lista).extracting(x -> x.evolucion().getId()).containsExactly(original.getId(), rectificacion.getId());
        assertThat(lista.get(0).rectificada()).isTrue();
        assertThat(lista.get(1).rectificada()).isFalse();
        assertThat(jdbc.queryForObject("select texto from evolucion_clinica where id = ?", String.class, original.getId()))
                .isEqualTo(TEXTO);
    }

    @Test
    void rectificarEvolucionDeOtroPacienteInexistenteOYaRectificadaFalla() {
        UUID otroPaciente = paciente(consultorioA(), "44444444");
        EvolucionClinica ajena = como(a, () -> service.registrar(otroPaciente, TEXTO, null, null));
        assertThatThrownBy(() -> registrar(TEXTO, null, ajena.getId())).isInstanceOf(ClinicaDatosInvalidosException.class);
        assertThatThrownBy(() -> registrar(TEXTO, null, UUID.randomUUID())).isInstanceOf(ClinicaDatosInvalidosException.class);

        EvolucionClinica original = registrar(TEXTO, null, null);
        registrar(TEXTO, null, original.getId());
        assertThatThrownBy(() -> registrar(TEXTO, null, original.getId())).isInstanceOf(CorreccionYaExisteException.class);
    }

    @Test
    void pacienteSinEvolucionesYLecturaAuditada() {
        int antes = auditoriasA("FICHA_LEIDA");
        assertThat(como(a, () -> service.listar(a.paciente()))).isEmpty();
        assertThat(auditoriasA("FICHA_LEIDA")).isEqualTo(antes + 1);
        assertThat(jdbc.queryForObject("select datos->>'seccion' from auditoria where accion = 'FICHA_LEIDA' and consultorio_id = ? order by id desc limit 1",
                String.class, consultorioA())).isEqualTo("EVOLUCIONES");
    }

    @Test
    void altaRechazadaNoDejaAuditoria() {
        int antes = auditoriasA("EVOLUCION_REGISTRO");
        assertThatThrownBy(() -> registrar("", null, null)).isInstanceOf(ClinicaDatosInvalidosException.class);
        assertThat(auditoriasA("EVOLUCION_REGISTRO")).isEqualTo(antes);
    }
}
