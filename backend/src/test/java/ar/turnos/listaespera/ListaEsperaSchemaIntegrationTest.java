package ar.turnos.listaespera;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

/** Spec waitlist, V8 (design D2): las restricciones protegen aunque falle el servicio. */
class ListaEsperaSchemaIntegrationTest extends AbstractListaEsperaTest {

    @Test
    void v8QuedaAplicada() {
        assertThat(jdbc.queryForObject("select success from flyway_schema_history where version = '8'", Boolean.class)).isTrue();
    }

    @Test
    void unaSolaInscripcionActivaPorPacienteYUnaNuevaTrasLaBaja() {
        UUID primera = inscripcion(a.consultorio(), a.paciente(), "2026-12-02", "2026-12-20");
        assertThatThrownBy(() -> inscripcion(a.consultorio(), a.paciente(), "2026-12-02", "2026-12-20"))
                .isInstanceOf(DataIntegrityViolationException.class);

        jdbc.update("update inscripcion_espera set estado = 'CANCELADA' where id = ?", primera);
        inscripcion(a.consultorio(), a.paciente(), "2026-12-02", "2026-12-20");
        assertThat(jdbc.queryForObject("select count(*) from inscripcion_espera where paciente_id = ?", Integer.class,
                a.paciente())).isEqualTo(2);
    }

    @Test
    void elTokenDeBajaEsUnico() {
        UUID otro = paciente(a.consultorio(), dniNuevo());
        UUID primera = inscripcion(a.consultorio(), a.paciente(), "2026-12-02", "2026-12-20");
        String hash = jdbc.queryForObject("select token_baja_hash from inscripcion_espera where id = ?", String.class, primera);
        assertThatThrownBy(() -> jdbc.update("insert into inscripcion_espera (id, consultorio_id, paciente_id, fecha_desde, fecha_hasta, estado, token_baja_hash) "
                + "values (?, ?, ?, '2026-12-02', '2026-12-20', 'ACTIVA', ?)", UUID.randomUUID(), a.consultorio(), otro, hash))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rangoInvertidoLoRechazaLaBase() {
        assertThatThrownBy(() -> inscripcion(a.consultorio(), a.paciente(), "2026-12-20", "2026-12-02"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void unTurnoLiberadoTieneComoMaximoUnaOferta() {
        UUID liberado = turno(a, a.paciente(), z("2026-12-03", "13:00"), "CANCELADO", false);
        oferta(a, liberado, z("2026-12-03", "13:00"), "ABIERTA", z("2026-12-03", "12:00"));
        assertThatThrownBy(() -> oferta(a, liberado, z("2026-12-03", "13:00"), "ABIERTA", z("2026-12-03", "12:00")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void ofertaConFinAnteriorAlInicioLaRechazaLaBase() {
        UUID liberado = turno(a, a.paciente(), z("2026-12-03", "13:00"), "CANCELADO", false);
        assertThatThrownBy(() -> jdbc.update("insert into oferta_hueco (id, consultorio_id, sillon_id, turno_liberado_id, prestacion_id, inicio, fin, estado, expira_at) "
                + "values (?, ?, ?, ?, ?, '2026-12-03T13:00Z', '2026-12-03T13:00Z', 'ABIERTA', now())",
                UUID.randomUUID(), a.consultorio(), a.sillon(), liberado, a.consulta()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void tomadaSiYSoloSiTieneTurnoAsignado() {
        UUID liberado = turno(a, a.paciente(), z("2026-12-03", "13:00"), "CANCELADO", false);
        UUID oferta = oferta(a, liberado, z("2026-12-03", "13:00"), "ABIERTA", z("2026-12-03", "12:00"));
        assertThatThrownBy(() -> jdbc.update("update oferta_hueco set estado = 'TOMADA' where id = ?", oferta))
                .isInstanceOf(DataIntegrityViolationException.class);
        UUID asignado = turno(a, a.paciente(), z("2026-12-04", "13:00"), "CONFIRMADO", false);
        assertThatThrownBy(() -> jdbc.update("update oferta_hueco set turno_asignado_id = ? where id = ?", asignado, oferta))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void elTokenDelEnvioEsUnicoYHayUnEnvioPorInscripcion() {
        UUID liberado = turno(a, a.paciente(), z("2026-12-03", "13:00"), "CANCELADO", false);
        UUID oferta = oferta(a, liberado, z("2026-12-03", "13:00"), "ABIERTA", z("2026-12-03", "12:00"));
        UUID inscripcion = inscripcion(a.consultorio(), paciente(a.consultorio(), dniNuevo()), "2026-12-02", "2026-12-20");
        envio(a.consultorio(), oferta, inscripcion);

        assertThatThrownBy(() -> envio(a.consultorio(), oferta, inscripcion)).isInstanceOf(DataIntegrityViolationException.class);

        UUID otra = inscripcion(a.consultorio(), paciente(a.consultorio(), dniNuevo()), "2026-12-02", "2026-12-20");
        String hash = jdbc.queryForObject("select token_hash from oferta_envio where oferta_id = ?", String.class, oferta);
        assertThatThrownBy(() -> jdbc.update("insert into oferta_envio (id, consultorio_id, oferta_id, inscripcion_id, token_hash, enviado_at) values (?, ?, ?, ?, ?, now())",
                UUID.randomUUID(), a.consultorio(), oferta, otra, hash)).isInstanceOf(DataIntegrityViolationException.class);
    }
}
