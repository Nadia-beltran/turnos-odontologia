package ar.turnos.turnos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import ar.turnos.auth.UsuarioSesion;

/** Spec clinic-agenda por la API real. El reloj está en 2026-12-01 09:00 local (12:00Z). */
class AgendaApiIntegrationTest extends AbstractAgendaApiTest {

    private ResultActions agenda(UsuarioSesion u, String desde, String hasta) throws Exception {
        return mvc.perform(get("/api/agenda").param("desde", desde).param("hasta", hasta).with(como(u)));
    }

    private ResultActions postJson(UsuarioSesion u, String url, String json) throws Exception {
        return mvc.perform(post(url).with(como(u)).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private ResultActions alta(UsuarioSesion u, UUID paciente, UUID prestacion, String inicioLocal, boolean sobreturno)
            throws Exception {
        return postJson(u, "/api/turnos", "{\"pacienteId\":\"" + paciente + "\",\"prestacionId\":\"" + prestacion
                + "\",\"inicio\":\"" + inicioLocal + "\",\"esSobreturno\":" + sobreturno + "}");
    }

    private ResultActions asistencia(UsuarioSesion u, UUID turno, String estado) throws Exception {
        return mvc.perform(patch("/api/turnos/" + turno + "/estado").with(como(u)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"estado\":\"" + estado + "\"}"));
    }

    private int contar(String sql, UUID id) {
        return jdbc.queryForObject(sql, Integer.class, id);
    }

    // --- Agenda ---

    @Test
    void agendaDelDiaEnHoraLocalConSobreturnoYPendientesSinDatosDeContacto() throws Exception {
        Clinica c = nuevoConsultorio();
        UUID p = paciente(c.id(), "33333333", "Ficticio");
        turno(c.id(), p, "2026-12-01T02:00:00Z", "RESERVADO", false); // 30/11 23:00 local: fuera
        UUID pendiente = turno(c.id(), p, "2026-12-01T11:00:00Z", "RESERVADO", false);
        UUID atendido = turno(c.id(), p, "2026-12-01T11:30:00Z", "ATENDIDO", false);
        UUID confirmado = turno(c.id(), p, "2026-12-01T13:00:00Z", "CONFIRMADO", false);
        UUID sobreturno = turno(c.id(), p, "2026-12-01T13:00:00Z", "RESERVADO", true);
        turno(c.id(), p, "2026-12-01T14:00:00Z", "CANCELADO", false);
        turno(c.id(), p, "2026-12-01T15:00:00Z", "REPROGRAMADO", false);
        UUID noche = turno(c.id(), p, "2026-12-02T02:30:00Z", "RESERVADO", false); // 01/12 23:30 local: dentro

        String cuerpo = agenda(c.recepcion(), "2026-12-01", "2026-12-01").andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(5)))
                .andExpect(jsonPath("$[0].id").value(pendiente.toString()))
                .andExpect(jsonPath("$[0].inicio").value("2026-12-01T08:00:00-03:00"))
                .andExpect(jsonPath("$[0].pendienteRegistrar").value(true))
                .andExpect(jsonPath("$[0].pacienteApellido").value("Ficticio"))
                .andExpect(jsonPath("$[0].prestacionNombre").value("Consulta"))
                .andExpect(jsonPath("$[1].id").value(atendido.toString()))
                .andExpect(jsonPath("$[1].pendienteRegistrar").value(false))
                .andExpect(jsonPath("$[4].id").value(noche.toString()))
                .andReturn().getResponse().getContentAsString();

        assertThat(cuerpo).contains(confirmado.toString(), sobreturno.toString(), "\"esSobreturno\":true")
                .doesNotContain("33333333", "@example.com", "0000-0001");
    }

    @Test
    void rangoInvertidoODemasiadoLargoResponde400() throws Exception {
        Clinica c = nuevoConsultorio();
        agenda(c.odontologo(), "2026-12-02", "2026-12-01").andExpect(status().isBadRequest());
        agenda(c.odontologo(), "2026-12-01", "2027-01-15").andExpect(status().isBadRequest());
        agenda(c.odontologo(), "2026-12-01", "2026-12-31").andExpect(status().isOk());
        agenda(c.odontologo(), "2026-12-01", "no-es-fecha").andExpect(status().isBadRequest());
    }

    @Test
    void sinSesionResponde401() throws Exception {
        mvc.perform(get("/api/agenda").param("desde", "2026-12-01").param("hasta", "2026-12-01"))
                .andExpect(status().isUnauthorized());
    }

    // --- Carga manual ---

    @Test
    void altaFueraDeHorarioCreaTurnoDelConsultorioYEncolaConfirmacion() throws Exception {
        Clinica c = nuevoConsultorio();
        UUID p = paciente(c.id(), "33333333", "Ficticio");

        String id = alta(c.recepcion(), p, consulta(c.id()), "2026-12-02T21:00", false).andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("RESERVADO"))
                .andExpect(jsonPath("$.origen").value("CONSULTORIO"))
                .andExpect(jsonPath("$.esSobreturno").value(false))
                .andExpect(jsonPath("$.inicio").value("2026-12-02T21:00:00-03:00"))
                .andExpect(jsonPath("$.fin").value("2026-12-02T21:30:00-03:00"))
                .andReturn().getResponse().getContentAsString().replaceAll(".*\"id\":\"([^\"]+)\".*", "$1");

        assertThat(contar("select count(*) from notificacion where consultorio_id = ? and tipo = 'RESERVA_CONFIRMADA'", c.id()))
                .isEqualTo(1);
        assertThat(contar("select count(*) from token_gestion where turno_id = ?", UUID.fromString(id))).isEqualTo(1);
    }

    @Test
    void altaConInicioPasadoResponde400SinCrearNada() throws Exception {
        Clinica c = nuevoConsultorio();
        UUID p = paciente(c.id(), "33333333", "Ficticio");

        alta(c.recepcion(), p, consulta(c.id()), "2026-12-01T08:00", false).andExpect(status().isBadRequest());
        alta(c.recepcion(), p, consulta(c.id()), "2026-12-01T09:00", false).andExpect(status().isBadRequest());

        assertThat(contar("select count(*) from turno where consultorio_id = ?", c.id())).isZero();
    }

    @Test
    void horarioOcupadoOfreceSobreturnoYElReintentoLoCrea() throws Exception {
        Clinica c = nuevoConsultorio();
        UUID p = paciente(c.id(), "33333333", "Ficticio");
        UUID otro = paciente(c.id(), "44444444", "Otro");
        turno(c.id(), otro, "2026-12-02T13:00:00Z", "CONFIRMADO", false);

        alta(c.recepcion(), p, consulta(c.id()), "2026-12-02T10:00", false).andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("/problems/horario-ocupado"))
                .andExpect(jsonPath("$.sobreturnoPosible").value(true));
        assertThat(contar("select count(*) from notificacion where consultorio_id = ? and tipo = 'RESERVA_CONFIRMADA'", c.id())).isZero();

        alta(c.recepcion(), p, consulta(c.id()), "2026-12-02T10:00", true).andExpect(status().isCreated())
                .andExpect(jsonPath("$.esSobreturno").value(true));
    }

    @Test
    void pacienteOPrestacionDeOtroConsultorioResponde404() throws Exception {
        Clinica a = nuevoConsultorio();
        Clinica b = nuevoConsultorio();
        UUID pa = paciente(a.id(), "33333333", "Ficticio");
        UUID pb = paciente(b.id(), "33333333", "Ficticio");

        alta(a.recepcion(), pb, consulta(a.id()), "2026-12-02T10:00", false).andExpect(status().isNotFound());
        alta(a.recepcion(), pa, consulta(b.id()), "2026-12-02T10:00", false).andExpect(status().isNotFound());
        assertThat(contar("select count(*) from turno where consultorio_id = ?", a.id())).isZero();
    }

    // --- Cancelar y reprogramar ---

    @Test
    void cancelacionAntesDelInicioQuedaPorConsultorioYEncolaAviso() throws Exception {
        Clinica c = nuevoConsultorio();
        UUID t = turno(c.id(), paciente(c.id(), "33333333", "Ficticio"), "2026-12-02T13:00:00Z", "CONFIRMADO", false);

        postJson(c.odontologo(), "/api/turnos/" + t + "/cancelar", "").andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("CANCELADO"));

        assertThat(jdbc.queryForObject("select cancelado_por from turno where id = ?", String.class, t)).isEqualTo("CONSULTORIO");
        assertThat(contar("select count(*) from notificacion where consultorio_id = ? and tipo = 'TURNO_CANCELADO'", c.id()))
                .isEqualTo(1);
    }

    @Test
    void cancelarUnTurnoYaEmpezadoResponde409() throws Exception {
        Clinica c = nuevoConsultorio();
        UUID t = turno(c.id(), paciente(c.id(), "33333333", "Ficticio"), "2026-12-01T11:55:00Z", "RESERVADO", false);

        postJson(c.odontologo(), "/api/turnos/" + t + "/cancelar", "").andExpect(status().isConflict());

        assertThat(estado(t)).isEqualTo("RESERVADO");
    }

    @Test
    void cancelarUnTurnoYaCanceladoResponde409() throws Exception {
        Clinica c = nuevoConsultorio();
        UUID t = turno(c.id(), paciente(c.id(), "33333333", "Ficticio"), "2026-12-02T13:00:00Z", "CANCELADO", false);

        postJson(c.odontologo(), "/api/turnos/" + t + "/cancelar", "").andExpect(status().isConflict());
    }

    @Test
    void reprogramacionValidaDevuelveElTurnoNuevo() throws Exception {
        Clinica c = nuevoConsultorio();
        UUID t = turno(c.id(), paciente(c.id(), "33333333", "Ficticio"), "2026-12-02T13:00:00Z", "CONFIRMADO", false);

        postJson(c.recepcion(), "/api/turnos/" + t + "/reprogramar", "{\"inicio\":\"2026-12-03T15:00\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("RESERVADO"))
                .andExpect(jsonPath("$.inicio").value("2026-12-03T15:00:00-03:00"));

        assertThat(estado(t)).isEqualTo("REPROGRAMADO");
        assertThat(contar("select count(*) from notificacion where consultorio_id = ? and tipo = 'TURNO_REPROGRAMADO'", c.id()))
                .isEqualTo(1);
    }

    @Test
    void reprogramarAHorarioOcupadoOPasadoDejaElOriginalIntacto() throws Exception {
        Clinica c = nuevoConsultorio();
        UUID p = paciente(c.id(), "33333333", "Ficticio");
        UUID t = turno(c.id(), p, "2026-12-02T13:00:00Z", "CONFIRMADO", false);
        turno(c.id(), paciente(c.id(), "44444444", "Otro"), "2026-12-03T18:00:00Z", "RESERVADO", false);

        postJson(c.recepcion(), "/api/turnos/" + t + "/reprogramar", "{\"inicio\":\"2026-12-03T15:00\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.sobreturnoPosible").value(false));
        postJson(c.recepcion(), "/api/turnos/" + t + "/reprogramar", "{\"inicio\":\"2026-12-01T08:00\"}")
                .andExpect(status().isBadRequest());

        assertThat(estado(t)).isEqualTo("CONFIRMADO");
        assertThat(contar("select count(*) from turno where consultorio_id = ?", c.id())).isEqualTo(2);
    }

    @Test
    void reprogramarUnTurnoYaEmpezadoResponde409() throws Exception {
        Clinica c = nuevoConsultorio();
        UUID t = turno(c.id(), paciente(c.id(), "33333333", "Ficticio"), "2026-12-01T11:55:00Z", "CONFIRMADO", false);

        postJson(c.recepcion(), "/api/turnos/" + t + "/reprogramar", "{\"inicio\":\"2026-12-03T15:00\"}")
                .andExpect(status().isConflict());
        assertThat(estado(t)).isEqualTo("CONFIRMADO");
    }

    // --- Asistencia ---

    @Test
    void registroYCorreccionDeAsistenciaAuditados() throws Exception {
        Clinica c = nuevoConsultorio();
        UUID t = turno(c.id(), paciente(c.id(), "33333333", "Ficticio"), "2026-12-01T11:40:00Z", "CONFIRMADO", false);

        asistencia(c.recepcion(), t, "AUSENTE").andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("AUSENTE"))
                .andExpect(jsonPath("$.pendienteRegistrar").value(false));
        asistencia(c.recepcion(), t, "ATENDIDO").andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("ATENDIDO"));
        asistencia(c.recepcion(), t, "ATENDIDO").andExpect(status().isOk());

        assertThat(jdbc.queryForObject("select datos->>'estadoPrevio' from auditoria where accion = 'TURNO_ASISTENCIA_CORREGIDA' and entidad_id = ?",
                String.class, t)).isEqualTo("AUSENTE");
        assertThat(contar("select count(*) from auditoria where entidad_id = ?", t)).isEqualTo(2);
    }

    @Test
    void asistenciaAntesDelInicioResponde409() throws Exception {
        Clinica c = nuevoConsultorio();
        UUID t = turno(c.id(), paciente(c.id(), "33333333", "Ficticio"), "2026-12-01T12:10:00Z", "RESERVADO", false);

        asistencia(c.recepcion(), t, "ATENDIDO").andExpect(status().isConflict());
        assertThat(estado(t)).isEqualTo("RESERVADO");
    }

    @Test
    void asistenciaConOtroEstadoResponde400() throws Exception {
        Clinica c = nuevoConsultorio();
        UUID t = turno(c.id(), paciente(c.id(), "33333333", "Ficticio"), "2026-12-01T11:40:00Z", "RESERVADO", false);

        asistencia(c.recepcion(), t, "CONFIRMADO").andExpect(status().isBadRequest());
        asistencia(c.recepcion(), t, "NO_EXISTE").andExpect(status().isBadRequest());
        assertThat(estado(t)).isEqualTo("RESERVADO");
    }

    // --- Aislamiento ---

    @Test
    void turnoDeOtroConsultorioNoSeVeNiSeModifica() throws Exception {
        Clinica a = nuevoConsultorio();
        Clinica b = nuevoConsultorio();
        UUID tb = turno(b.id(), paciente(b.id(), "33333333", "Ficticio"), "2026-12-02T13:00:00Z", "CONFIRMADO", false);

        postJson(a.recepcion(), "/api/turnos/" + tb + "/cancelar", "").andExpect(status().isNotFound());
        postJson(a.recepcion(), "/api/turnos/" + tb + "/reprogramar", "{\"inicio\":\"2026-12-03T15:00\"}")
                .andExpect(status().isNotFound());
        asistencia(a.recepcion(), tb, "ATENDIDO").andExpect(status().isNotFound());
        agenda(a.recepcion(), "2026-12-02", "2026-12-02").andExpect(jsonPath("$", hasSize(0)));

        assertThat(estado(tb)).isEqualTo("CONFIRMADO");
    }
}
