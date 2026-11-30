package ar.turnos.turnos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;

import ar.turnos.shared.tenancy.TenantContext;
import ar.turnos.turnos.TurnosTestConfig.AvisosDePrueba;

/**
 * C-15, spec appointment-self-service: consulta, confirmación, cancelación y reprogramación por token, por la API real.
 * Reloj fijo en 2026-12-01 09:00 de Buenos Aires (12:00Z). El consultorio atiende los miércoles de 09:00 a 12:00.
 */
@TestPropertySource(properties = {
        "app.public.limite-tasa.reservas.capacidad=100000",
        "app.public.limite-tasa.consultas.capacidad=100000" })
class GestionTurnoApiIntegrationTest extends AbstractAgendaApiTest {

    private static final String DNI = "30111222";

    @Autowired
    TurnoService turnoService;
    @Autowired
    TokenService tokens;
    @Autowired
    AvisosDePrueba avisos;

    private UUID cid;
    private UUID paciente;

    @BeforeEach
    void clinica() throws Exception {
        avisos.recibidos().clear();
        Clinica c = nuevoConsultorio();
        cid = c.id();
        jdbc.update("update consultorio set estado = 'ACTIVO', plan = 'PAGO' where id = ?", cid);
        jdbc.update("delete from horario_atencion where consultorio_id = ?", cid);
        jdbc.update("insert into horario_atencion (id, consultorio_id, dia_semana, hora_inicio, hora_fin) values (?, ?, 3, '09:00', '12:00')",
                UUID.randomUUID(), cid);
        paciente = paciente(cid, DNI, "Ficticio");
    }

    /** Turno creado por el servicio (con su recordatorio) y su token en claro, que el alta no devuelve. */
    private record Caso(UUID turno, String token) {
    }

    private Caso caso(String inicioUtc) {
        return TenantContext.ejecutarCon(cid, () -> {
            Turno t = turnoService.crear(paciente, consulta(cid), Instant.parse(inicioUtc), OrigenTurno.CONSULTORIO, false);
            tokens.revocar(t.getId());
            return new Caso(t.getId(), tokens.emitir(t.getId()));
        });
    }

    private ResultActions consultar(String token) throws Exception {
        return mvc.perform(get("/api/public/turnos/" + token));
    }

    private ResultActions accion(String token, String nombre) throws Exception {
        return mvc.perform(post("/api/public/turnos/" + token + "/" + nombre));
    }

    private ResultActions reprogramar(String token, String nuevoInicio) throws Exception {
        return mvc.perform(post("/api/public/turnos/" + token + "/reprogramar").contentType(MediaType.APPLICATION_JSON)
                .content("{\"nuevoInicio\":\"" + nuevoInicio + "\"}"));
    }

    private int notificaciones(String tipo) {
        return contar("select count(*) from notificacion where consultorio_id = ? and tipo = ?", cid, tipo);
    }

    private int auditorias(String accion, UUID turno) {
        return contar("select count(*) from auditoria where accion = ? and entidad_id = ?", accion, turno);
    }

    // --- Consulta

    @Test
    void consultaConMasDe24HorasDevuelveDatosContactoYAccionesSinDatosSensibles() throws Exception {
        Caso c = caso("2026-12-04T13:00:00Z"); // 10:00 en Buenos Aires, dentro de 3 días
        String slug = jdbc.queryForObject("select slug from consultorio where id = ?", String.class, cid);

        consultar(c.token()).andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("RESERVADO"))
                .andExpect(jsonPath("$.inicio").value(startsWith("2026-12-04T10:00")))
                .andExpect(jsonPath("$.inicio").value(containsString("-03:00")))
                .andExpect(jsonPath("$.limiteCancelacion").value(startsWith("2026-12-03T10:00")))
                .andExpect(jsonPath("$.prestacion").value("Consulta"))
                .andExpect(jsonPath("$.prestacionId").value(consulta(cid).toString()))
                .andExpect(jsonPath("$.consultorio.slug").value(slug))
                .andExpect(jsonPath("$.consultorio.zonaHoraria").value("America/Argentina/Buenos_Aires"))
                .andExpect(jsonPath("$.acciones.confirmar").value(true))
                .andExpect(jsonPath("$.acciones.cancelar").value(true))
                .andExpect(jsonPath("$.acciones.reprogramar").value(true))
                .andExpect(content().string(not(containsString(DNI))))
                .andExpect(content().string(not(containsString(c.token()))));
    }

    @Test
    void consultaConMenosDe24HorasSoloPermiteConfirmar() throws Exception {
        Caso c = caso("2026-12-02T11:00:00Z"); // dentro de 23 h
        TenantContext.ejecutarCon(cid, () -> turnoService.confirmar(c.turno()));

        consultar(c.token()).andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("CONFIRMADO"))
                .andExpect(jsonPath("$.acciones.confirmar").value(true))
                .andExpect(jsonPath("$.acciones.cancelar").value(false))
                .andExpect(jsonPath("$.acciones.reprogramar").value(false));
    }

    @Test
    void turnoCanceladoSeConsultaSinAcciones() throws Exception {
        Caso c = caso("2026-12-04T13:00:00Z");
        TenantContext.ejecutarCon(cid, () -> turnoService.cancelar(c.turno(), CanceladoPor.CONSULTORIO));

        consultar(c.token()).andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("CANCELADO"))
                .andExpect(jsonPath("$.acciones.confirmar").value(false))
                .andExpect(jsonPath("$.acciones.cancelar").value(false))
                .andExpect(jsonPath("$.acciones.reprogramar").value(false));
    }

    @Test
    void conFichaClinicaLasRespuestasNoMuestranDniNiEvolucionesNiToken() throws Exception {
        Caso c = caso("2026-12-04T13:00:00Z");
        UUID autor = jdbc.queryForObject("select id from usuario where consultorio_id = ? limit 1", UUID.class, cid);
        jdbc.update("insert into evolucion_clinica (id, consultorio_id, paciente_id, texto, autor_id) values (?, ?, ?, 'Texto clinico reservado XYZ', ?)",
                UUID.randomUUID(), cid, paciente, autor);

        String consulta = consultar(c.token()).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String confirmada = accion(c.token(), "confirmar").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(consulta + confirmada).doesNotContain(DNI).doesNotContain("Texto clinico").doesNotContain(c.token());
    }

    // --- Link no válido

    @Test
    void tokenRevocadoEs404ConMotivoYContactoDelConsultorio() throws Exception {
        Caso c = caso("2026-12-04T13:00:00Z");
        TenantContext.ejecutarCon(cid, () -> turnoService.reprogramar(c.turno(), Instant.parse("2026-12-02T13:00:00Z")));

        consultar(c.token()).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.type").value("/problems/link-no-valido"))
                .andExpect(jsonPath("$.motivo").value("REVOCADO"))
                .andExpect(jsonPath("$.contacto.email").exists());
    }

    @Test
    void tokenVencidoEs404YElTurnoNoCambia() throws Exception {
        Caso c = caso("2026-12-01T11:59:00Z"); // empezó hace un minuto

        accion(c.token(), "confirmar").andExpect(status().isNotFound())
                .andExpect(jsonPath("$.motivo").value("VENCIDO"))
                .andExpect(jsonPath("$.contacto").exists());

        assertThat(estado(c.turno())).isEqualTo("RESERVADO");
    }

    @Test
    void tokenInexistenteEs404SinDatosDeNingunConsultorio() throws Exception {
        consultar("token-que-nunca-se-emitio").andExpect(status().isNotFound())
                .andExpect(jsonPath("$.type").value("/problems/link-no-valido"))
                .andExpect(jsonPath("$.motivo").value("INEXISTENTE"))
                .andExpect(jsonPath("$", not(hasKey("contacto"))));
    }

    // --- Confirmar

    @Test
    void primeraConfirmacionAudita_laRepetidaNoAgregaNada() throws Exception {
        Caso c = caso("2026-12-01T14:00:00Z"); // dentro de 2 h

        accion(c.token(), "confirmar").andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("CONFIRMADO"));
        assertThat(auditorias("TURNO_CONFIRMADO", c.turno())).isEqualTo(1);
        int notificaciones = contar("select count(*) from notificacion where consultorio_id = ?", cid);

        accion(c.token(), "confirmar").andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("CONFIRMADO"));

        assertThat(auditorias("TURNO_CONFIRMADO", c.turno())).isEqualTo(1);
        assertThat(contar("select count(*) from notificacion where consultorio_id = ?", cid)).isEqualTo(notificaciones);
    }

    @Test
    void confirmarUnTurnoCanceladoEs409() throws Exception {
        Caso c = caso("2026-12-04T13:00:00Z");
        TenantContext.ejecutarCon(cid, () -> turnoService.cancelar(c.turno(), CanceladoPor.CONSULTORIO));

        accion(c.token(), "confirmar").andExpect(status().isConflict());

        assertThat(estado(c.turno())).isEqualTo("CANCELADO");
    }

    // --- Cancelar

    @Test
    void cancelarDentroDelPlazoLiberaEncolaAvisoDescartaElRecordatorioYAudita() throws Exception {
        Caso c = caso("2026-12-04T13:00:00Z");
        avisos.recibidos().clear();

        accion(c.token(), "cancelar").andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("CANCELADO"));

        assertThat(jdbc.queryForObject("select cancelado_por from turno where id = ?", String.class, c.turno())).isEqualTo("PACIENTE");
        assertThat(avisos.recibidos()).hasSize(1);
        assertThat(notificaciones("TURNO_CANCELADO")).isEqualTo(1);
        assertThat(jdbc.queryForObject("select estado from notificacion where turno_id = ? and tipo = 'RECORDATORIO'",
                String.class, c.turno())).isEqualTo("DESCARTADA");
        String auditoria = jdbc.queryForObject("select auditoria::text from auditoria where accion = 'TURNO_CANCELADO' and entidad_id = ?",
                String.class, c.turno());
        assertThat(auditoria).contains("PACIENTE").contains("LINK_PACIENTE").contains("RESERVADO").doesNotContain(c.token());
    }

    @Test
    void cancelarUnMinutoAntesDelLimiteSeAcepta() throws Exception {
        Caso c = caso("2026-12-02T12:01:00Z"); // dentro de 24 h y 1 minuto

        accion(c.token(), "cancelar").andExpect(status().isOk());

        assertThat(estado(c.turno())).isEqualTo("CANCELADO");
    }

    @Test
    void cancelarExactamenteEnElLimiteEs409ConContactoYSinCambios() throws Exception {
        Caso c = caso("2026-12-02T12:00:00Z"); // exactamente dentro de 24 h
        avisos.recibidos().clear();

        accion(c.token(), "cancelar").andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("/problems/fuera-de-plazo"))
                .andExpect(jsonPath("$.contacto.email").exists());

        assertThat(estado(c.turno())).isEqualTo("RESERVADO");
        assertThat(avisos.recibidos()).isEmpty();
        assertThat(notificaciones("TURNO_CANCELADO")).isZero();
    }

    @Test
    void limiteEnBuenosAiresNoSeDesplazaPorLaZona() throws Exception {
        // Turno del día 2 a las 09:00 locales (12:00Z); el día 1 a las 09:30 locales (12:30Z) el límite de las 09:00 ya pasó.
        Caso c = caso("2026-12-02T12:00:00Z");
        reloj.fijar(Instant.parse("2026-12-01T12:30:00Z"));

        reprogramar(c.token(), "2026-12-02T10:00:00-03:00").andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("/problems/fuera-de-plazo"));

        assertThat(estado(c.turno())).isEqualTo("RESERVADO");
    }

    @Test
    void cancelarDeNuevoEs200SinOtroAvisoNiOtroEmailNiAuditoria() throws Exception {
        Caso c = caso("2026-12-04T13:00:00Z");
        accion(c.token(), "cancelar").andExpect(status().isOk());
        avisos.recibidos().clear();

        accion(c.token(), "cancelar").andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("CANCELADO"));

        assertThat(avisos.recibidos()).isEmpty();
        assertThat(notificaciones("TURNO_CANCELADO")).isEqualTo(1);
        assertThat(auditorias("TURNO_CANCELADO", c.turno())).isEqualTo(1);
    }

    @Test
    void reintentoDeCancelarTrasElLimiteSigueSiendo200() throws Exception {
        Caso c = caso("2026-12-04T13:00:00Z");
        accion(c.token(), "cancelar").andExpect(status().isOk());
        reloj.fijar(Instant.parse("2026-12-04T12:00:00Z")); // ya pasó el límite

        accion(c.token(), "cancelar").andExpect(status().isOk());
    }

    // --- Reprogramar

    @Test
    void reprogramarConExitoRotaElTokenYNoLoDevuelve() throws Exception {
        Caso c = caso("2026-12-04T13:00:00Z");
        String cuerpo = reprogramar(c.token(), "2026-12-02T10:00:00-03:00").andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("RESERVADO"))
                .andExpect(jsonPath("$.inicio").value(startsWith("2026-12-02T10:00")))
                .andExpect(jsonPath("$.fin").value(startsWith("2026-12-02T10:30")))
                .andReturn().getResponse().getContentAsString();

        assertThat(estado(c.turno())).isEqualTo("REPROGRAMADO");
        UUID nuevo = jdbc.queryForObject("select id from turno where turno_origen_id = ?", UUID.class, c.turno());
        String link = jdbc.queryForObject("select payload->>'link' from notificacion where consultorio_id = ? and tipo = 'TURNO_REPROGRAMADO'",
                String.class, cid);
        String tokenNuevo = link.substring(link.indexOf("/t/") + 3);
        assertThat(tokens.resolver(tokenNuevo).turnoId()).isEqualTo(nuevo);
        assertThat(cuerpo).doesNotContain(tokenNuevo).doesNotContain(c.token());
        consultar(c.token()).andExpect(status().isNotFound()).andExpect(jsonPath("$.motivo").value("REVOCADO"));
    }

    @Test
    void reintentarConElTokenViejoEs404YNoCreaOtroTurno() throws Exception {
        Caso c = caso("2026-12-04T13:00:00Z");
        reprogramar(c.token(), "2026-12-02T10:00:00-03:00").andExpect(status().isOk());
        int turnos = contar("select count(*) from turno where consultorio_id = ?", cid);

        reprogramar(c.token(), "2026-12-02T10:30:00-03:00").andExpect(status().isNotFound())
                .andExpect(jsonPath("$.type").value("/problems/link-no-valido"))
                .andExpect(jsonPath("$.motivo").value("REVOCADO"));

        assertThat(contar("select count(*) from turno where consultorio_id = ?", cid)).isEqualTo(turnos);
    }

    @Test
    void horarioOcupadoEs409SinSobreturnoYElOriginalQuedaIntacto() throws Exception {
        Caso c = caso("2026-12-04T13:00:00Z");
        caso("2026-12-02T13:00:00Z"); // otro turno activo en el horario pedido (10:00 locales)
        int emails = notificaciones("TURNO_REPROGRAMADO");

        reprogramar(c.token(), "2026-12-02T10:00:00-03:00").andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("/problems/horario-ocupado"))
                .andExpect(jsonPath("$", not(hasKey("sobreturnoPosible"))));

        assertThat(estado(c.turno())).isEqualTo("RESERVADO");
        assertThat(notificaciones("TURNO_REPROGRAMADO")).isEqualTo(emails);
        consultar(c.token()).andExpect(status().isOk());
    }

    @Test
    void horarioFueraDeLaAtencionEs409YElOriginalNoCambia() throws Exception {
        Caso c = caso("2026-12-04T13:00:00Z");

        reprogramar(c.token(), "2026-12-02T20:00:00-03:00").andExpect(status().isConflict());

        assertThat(estado(c.turno())).isEqualTo("RESERVADO");
        consultar(c.token()).andExpect(status().isOk());
    }

    @Test
    void reprogramarFueraDePlazoEs409() throws Exception {
        Caso c = caso("2026-12-02T11:00:00Z"); // dentro de 23 h

        reprogramar(c.token(), "2026-12-02T10:00:00-03:00").andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("/problems/fuera-de-plazo"));
    }
}
