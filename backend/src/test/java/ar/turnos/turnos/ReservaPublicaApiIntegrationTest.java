package ar.turnos.turnos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Spec online-booking por la API real, sin sesión. Reloj: 2026-12-01 09:00 local. Cada clínica atiende el miércoles
 * 2026-12-02 de 09:00 a 10:00 (12:00Z a 13:00Z) y {@code Consulta} dura 30 minutos: inicios 09:00, 09:15 y 09:30.
 */
@TestPropertySource(properties = {
        "app.plan.gratuito.reservas-online-mes=2",
        "app.public.limite-tasa.reservas.capacidad=100000",
        "app.public.limite-tasa.consultas.capacidad=100000" })
class ReservaPublicaApiIntegrationTest extends AbstractAgendaApiTest {

    private static final String NUEVE = "2026-12-02T09:00:00-03:00";

    private record Pub(UUID id, String slug, UUID consulta) {
    }

    private Pub clinica(String estado, String plan) throws Exception {
        Clinica c = nuevoConsultorio();
        jdbc.update("update consultorio set estado = ?, plan = ?, telefono = '+54 11 5555-0000' where id = ?", estado, plan, c.id());
        jdbc.update("delete from horario_atencion where consultorio_id = ?", c.id());
        jdbc.update("insert into horario_atencion (id, consultorio_id, dia_semana, hora_inicio, hora_fin) values (?, ?, 3, '09:00', '10:00')",
                UUID.randomUUID(), c.id());
        String slug = jdbc.queryForObject("select slug from consultorio where id = ?", String.class, c.id());
        return new Pub(c.id(), slug, consulta(c.id()));
    }

    private Pub activa() throws Exception {
        return clinica("ACTIVO", "PAGO");
    }

    private ResultActions leer(String url) throws Exception {
        return mvc.perform(get(url));
    }

    private ResultActions reservar(Pub p, String inicio, String dni, String apellido, String email) throws Exception {
        return enviar(p, p.consulta(), inicio, dni, apellido, email);
    }

    private ResultActions enviar(Pub p, UUID prestacion, String inicio, String dni, String apellido, String email) throws Exception {
        return mvc.perform(post("/api/public/c/" + p.slug() + "/reservas").contentType(MediaType.APPLICATION_JSON)
                .content("{\"prestacionId\":\"" + prestacion + "\",\"inicio\":\"" + inicio + "\",\"nombre\":\"Paciente\","
                        + "\"apellido\":\"" + apellido + "\",\"dni\":\"" + dni + "\",\"email\":\"" + email
                        + "\",\"telefono\":\"+54 11 4444-0000\"}"));
    }

    private void turnoOnline(Pub p, UUID paciente, String inicioUtc, String estado) {
        Instant inicio = Instant.parse(inicioUtc);
        // created_at = AHORA: el límite del plan cuenta por mes del reloj de prueba, no por el now() real de la base
        jdbc.update("insert into turno (id, consultorio_id, sillon_id, paciente_id, prestacion_id, inicio, fin, estado, origen, created_at) "
                + "values (?, ?, (select id from sillon where consultorio_id = ?), ?, ?, ?, ?, ?, 'ONLINE', ?)",
                UUID.randomUUID(), p.id(), p.id(), paciente, p.consulta(), java.sql.Timestamp.from(inicio),
                java.sql.Timestamp.from(inicio.plusSeconds(1800)), estado, java.sql.Timestamp.from(AHORA));
    }

    private void prestacion(UUID id, UUID consultorio, String nombre, boolean reservable, boolean activa) {
        jdbc.update("insert into prestacion (id, consultorio_id, nombre, duracion_min, reservable_online, activa) values (?, ?, ?, 30, ?, ?)",
                id, consultorio, nombre, reservable, activa);
    }

    // --- Lecturas ---

    @Test
    void consultorioActivoSeLeeSinSesion() throws Exception {
        Pub p = activa();
        leer("/api/public/c/" + p.slug()).andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Consultorio Prueba"))
                .andExpect(jsonPath("$.telefono").value("+54 11 5555-0000"))
                .andExpect(jsonPath("$.aceptaReservas").value(true))
                .andExpect(jsonPath("$.zonaHoraria").value("America/Argentina/Buenos_Aires"));
    }

    @Test
    void slugInexistenteEs404() throws Exception {
        leer("/api/public/c/no-existe").andExpect(status().isNotFound());
    }

    @Test
    void suspendidoYPendienteNoAceptanReservasPeroDanContacto() throws Exception {
        for (String estado : new String[] { "SUSPENDIDO", "PENDIENTE_VERIFICACION" }) {
            Pub p = clinica(estado, "PAGO");
            leer("/api/public/c/" + p.slug()).andExpect(status().isOk()).andExpect(jsonPath("$.aceptaReservas").value(false))
                    .andExpect(jsonPath("$.telefono").value("+54 11 5555-0000"));
            leer("/api/public/c/" + p.slug() + "/disponibilidad?prestacion=" + p.consulta() + "&desde=2026-12-02&hasta=2026-12-02")
                    .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        }
    }

    @Test
    void planGratuitoEnElLimiteNoAceptaYPagoSi() throws Exception {
        Pub gratis = clinica("ACTIVO", "GRATUITO");
        UUID pac = paciente(gratis.id(), "30111222", "Ficticio");
        turnoOnline(gratis, pac, "2026-12-03T12:00:00Z", "RESERVADO");
        leer("/api/public/c/" + gratis.slug()).andExpect(jsonPath("$.aceptaReservas").value(true));
        turnoOnline(gratis, pac, "2026-12-04T12:00:00Z", "CANCELADO");
        leer("/api/public/c/" + gratis.slug()).andExpect(jsonPath("$.aceptaReservas").value(false));

        Pub pago = clinica("ACTIVO", "PAGO");
        UUID pac2 = paciente(pago.id(), "30111223", "Ficticio");
        for (int i = 0; i < 3; i++) {
            turnoOnline(pago, pac2, "2026-12-0" + (3 + i) + "T12:00:00Z", "RESERVADO");
        }
        leer("/api/public/c/" + pago.slug()).andExpect(jsonPath("$.aceptaReservas").value(true));
    }

    @Test
    void prestacionesSoloActivasYReservables() throws Exception {
        Pub p = activa();
        prestacion(UUID.randomUUID(), p.id(), "Cirugia", false, true);
        prestacion(UUID.randomUUID(), p.id(), "Blanqueamiento", true, false);
        leer("/api/public/c/" + p.slug() + "/prestaciones").andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.nombre == 'Consulta')]").exists())
                .andExpect(jsonPath("$[?(@.nombre == 'Cirugia')]").doesNotExist())
                .andExpect(jsonPath("$[?(@.nombre == 'Blanqueamiento')]").doesNotExist());
    }

    @Test
    void disponibilidadEnLaZonaDelConsultorio() throws Exception {
        Pub p = activa();
        leer("/api/public/c/" + p.slug() + "/disponibilidad?prestacion=" + p.consulta() + "&desde=2026-12-02&hasta=2026-12-02")
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[0]").value(NUEVE)).andExpect(jsonPath("$[2]").value("2026-12-02T09:30:00-03:00"));
    }

    @Test
    void disponibilidadConPrestacionAjenaOInvalidaYRangoInvalido() throws Exception {
        Pub a = activa();
        Pub b = activa();
        leer("/api/public/c/" + a.slug() + "/disponibilidad?prestacion=" + b.consulta() + "&desde=2026-12-02&hasta=2026-12-02")
                .andExpect(status().isNotFound());
        UUID noReservable = UUID.randomUUID();
        prestacion(noReservable, a.id(), "Cirugia", false, true);
        leer("/api/public/c/" + a.slug() + "/disponibilidad?prestacion=" + noReservable + "&desde=2026-12-02&hasta=2026-12-02")
                .andExpect(status().isNotFound());
        leer("/api/public/c/" + a.slug() + "/disponibilidad?prestacion=" + a.consulta() + "&desde=2026-12-02&hasta=2027-02-02")
                .andExpect(status().isBadRequest());
        leer("/api/public/c/" + a.slug() + "/disponibilidad?prestacion=" + a.consulta() + "&desde=2026-12-03&hasta=2026-12-02")
                .andExpect(status().isBadRequest());
    }

    // --- Reserva ---

    @Test
    void pacienteNuevoReservaYQuedaConfirmacionSinDniNiToken() throws Exception {
        Pub p = activa();
        String cuerpo = reservar(p, NUEVE, "30.111.222", "Ficticio", "paciente.ficticio@example.com")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.inicio").value(NUEVE))
                .andReturn().getResponse().getContentAsString();
        assertThat(cuerpo).doesNotContain("30111222").doesNotContain("30.111.222").doesNotContain("/t/").doesNotContain("token");
        assertThat(contar("select count(*) from paciente where consultorio_id = ? and dni = '30111222'", p.id())).isEqualTo(1);
        assertThat(contar("select count(*) from turno where consultorio_id = ? and estado = 'RESERVADO' and origen = 'ONLINE'", p.id()))
                .isEqualTo(1);
        assertThat(contar("select count(*) from notificacion where destinatario = 'paciente.ficticio@example.com' and tipo = 'RESERVA_CONFIRMADA'"))
                .isEqualTo(1);
    }

    @Test
    void datosInvalidosSonBadRequestConDetallePorCampoYNoCreanNada() throws Exception {
        Pub p = activa();
        reservar(p, NUEVE, "12AB", "Ficticio", "paciente.ficticio@example.com").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("dni"));
        reservar(p, NUEVE, "30111222", "Ficticio", "no-es-un-email").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("email"));
        assertThat(contar("select count(*) from turno where consultorio_id = ?", p.id())).isZero();
        assertThat(contar("select count(*) from paciente where consultorio_id = ?", p.id())).isZero();
    }

    @Test
    void apellidoConOtraGrafiaReusaAlPacienteYActualizaElContacto() throws Exception {
        Pub p = activa();
        UUID pac = paciente(p.id(), "30111222", "Gomez");
        reservar(p, NUEVE, "30111222", "GOMEZ", "nuevo@example.com").andExpect(status().isCreated());
        assertThat(contar("select count(*) from turno where paciente_id = ?", pac)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select email from paciente where id = ?", String.class, pac)).isEqualTo("nuevo@example.com");
        assertThat(jdbc.queryForObject("select apellido from paciente where id = ?", String.class, pac)).isEqualTo("Gomez");
    }

    @Test
    void apellidoDistintoEs422ConContactoYNoCambiaNada() throws Exception {
        Pub p = activa();
        UUID pac = paciente(p.id(), "30111222", "Gomez");
        reservar(p, NUEVE, "30111222", "Perez", "otro@example.com").andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.type").value("/problems/contactar-consultorio"))
                .andExpect(jsonPath("$.contacto.telefono").value("+54 11 5555-0000"));
        assertThat(contar("select count(*) from turno where consultorio_id = ?", p.id())).isZero();
        assertThat(jdbc.queryForObject("select email from paciente where id = ?", String.class, pac))
                .isEqualTo("paciente.30111222@example.com");
    }

    @Test
    void terceraReservaOnlineDelDniEs422PeroCanceladosYDelConsultorioNoCuentan() throws Exception {
        Pub p = activa();
        UUID pac = paciente(p.id(), "30111222", "Ficticio");
        turnoOnline(p, pac, "2026-12-03T12:00:00Z", "RESERVADO");
        turnoOnline(p, pac, "2026-12-04T12:00:00Z", "CONFIRMADO");
        reservar(p, NUEVE, "30111222", "Ficticio", "x@example.com").andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.type").value("/problems/limite-turnos-dni"));
        assertThat(contar("select count(*) from turno where paciente_id = ?", pac)).isEqualTo(2);

        jdbc.update("update turno set estado = 'CANCELADO' where paciente_id = ? and inicio = ?", pac,
                java.sql.Timestamp.from(Instant.parse("2026-12-04T12:00:00Z")));
        reservar(p, NUEVE, "30111222", "Ficticio", "x@example.com").andExpect(status().isCreated());

        Pub q = activa();
        UUID pacQ = paciente(q.id(), "30111224", "Ficticio");
        turno(q.id(), pacQ, "2026-12-03T12:00:00Z", "RESERVADO", false);
        turno(q.id(), pacQ, "2026-12-04T12:00:00Z", "RESERVADO", false);
        reservar(q, NUEVE, "30111224", "Ficticio", "y@example.com").andExpect(status().isCreated());
    }

    @Test
    void horarioFueraDeLaDisponibilidadOOcupadoEs409ConAlternativas() throws Exception {
        Pub p = activa();
        reservar(p, "2026-12-02T03:00:00-03:00", "30111222", "Ficticio", "x@example.com").andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("/problems/horario-ocupado"))
                // 3 inicios del 02/12 + 3 del 09/12 (también miércoles, dentro de los 7 días), tope 5
                .andExpect(jsonPath("$.alternativas", hasSize(5)))
                .andExpect(jsonPath("$.alternativas[0]").value(NUEVE));
        reservar(p, NUEVE, "30111222", "Ficticio", "x@example.com").andExpect(status().isCreated());
        reservar(p, NUEVE, "30111225", "Otro", "z@example.com").andExpect(status().isConflict())
                .andExpect(jsonPath("$.alternativas", not(hasItem(NUEVE))))
                .andExpect(jsonPath("$.alternativas[0]").value("2026-12-02T09:30:00-03:00"));
        assertThat(contar("select count(*) from turno where consultorio_id = ? and estado = 'RESERVADO'", p.id())).isEqualTo(1);
        assertThat(contar("select count(*) from notificacion where destinatario = 'z@example.com'")).isZero();
    }

    @Test
    void consultorioNoActivoOPlanAgotadoEs409ConContactoYSinTurno() throws Exception {
        Pub pendiente = clinica("PENDIENTE_VERIFICACION", "PAGO");
        reservar(pendiente, NUEVE, "30111222", "Ficticio", "x@example.com").andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("/problems/reservas-no-disponibles"))
                .andExpect(jsonPath("$.contacto.email").exists());
        assertThat(contar("select count(*) from turno where consultorio_id = ?", pendiente.id())).isZero();

        Pub gratis = clinica("ACTIVO", "GRATUITO");
        UUID pac = paciente(gratis.id(), "30111226", "Ficticio");
        turnoOnline(gratis, pac, "2026-12-03T12:00:00Z", "RESERVADO");
        turnoOnline(gratis, pac, "2026-12-04T12:00:00Z", "RESERVADO");
        reservar(gratis, NUEVE, "30111227", "Ficticio", "w@example.com").andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("/problems/reservas-no-disponibles"));
    }

    @Test
    void prestacionNoReservableEs404() throws Exception {
        Pub p = activa();
        UUID cirugia = UUID.randomUUID();
        prestacion(cirugia, p.id(), "Cirugia", false, true);
        enviar(p, cirugia, NUEVE, "30111222", "Ficticio", "x@example.com").andExpect(status().isNotFound());
        assertThat(contar("select count(*) from paciente where consultorio_id = ?", p.id())).isZero();
    }
}
