package ar.turnos.listaespera;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Spec waitlist, "Límite de tasa en la inscripción pública" (C-17 P9): cupo de 2 por IP, con valores de prueba. */
@TestPropertySource(properties = {
        "app.public.limite-tasa.inscripciones.capacidad=2",
        "app.public.limite-tasa.reservas.capacidad=1",
        "app.public.limite-tasa.consultas.capacidad=100000" })
class InscripcionLimiteTasaIntegrationTest extends AbstractListaEsperaTest {

    private static RequestPostProcessor desde(String ip) {
        return request -> {
            request.setRemoteAddr(ip);
            return request;
        };
    }

    private ResultActions inscribir(String ip, String dni) throws Exception {
        return mvc.perform(post("/api/public/c/" + slug(a.consultorio()) + "/lista-espera").with(desde(ip))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"fechaDesde\":\"2026-12-02\",\"fechaHasta\":\"2026-12-20\",\"nombre\":\"Paciente\",\"apellido\":\"Ficticio\","
                        + "\"dni\":\"" + dni + "\",\"email\":\"p" + dni + "@example.com\",\"telefono\":\"+54 11 4444-0000\"}"));
    }

    @Test
    void laInscripcionSiguienteAlCupoEs429SinCrearNadaYOtraIpNoSeAfecta() throws Exception {
        inscribir("10.3.0.1", "30113001").andExpect(status().isCreated());
        inscribir("10.3.0.1", "30113002").andExpect(status().isCreated());

        inscribir("10.3.0.1", "30113003").andExpect(status().isTooManyRequests());

        assertThat(contar("select count(*) from inscripcion_espera where consultorio_id = ?", a.consultorio())).isEqualTo(2);
        assertThat(contar("select count(*) from paciente where consultorio_id = ? and dni = '30113003'", a.consultorio())).isZero();
        assertThat(contar("select count(*) from notificacion where consultorio_id = ? and tipo = 'INSCRIPCION_ESPERA'", a.consultorio()))
                .isEqualTo(2);
        inscribir("10.3.0.2", "30113003").andExpect(status().isCreated());
    }

    @Test
    void elCupoDeInscripcionesNoAfectaAReservasNiConsultas() throws Exception {
        inscribir("10.4.0.1", "30114001").andExpect(status().isCreated());
        inscribir("10.4.0.1", "30114002").andExpect(status().isCreated());
        inscribir("10.4.0.1", "30114003").andExpect(status().isTooManyRequests());

        // la reserva tiene su propio cupo (1): sigue disponible aunque este agotado el de inscripciones
        mvc.perform(post("/api/public/c/" + slug(a.consultorio()) + "/reservas").with(desde("10.4.0.1"))
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/public/c/" + slug(a.consultorio())).with(desde("10.4.0.1"))).andExpect(status().isOk());
    }
}
