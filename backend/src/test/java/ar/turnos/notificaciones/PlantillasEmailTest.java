package ar.turnos.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

/** Spec email-notifications: contenido HTML y texto plano, escapado y sin imágenes remotas (design D6). */
class PlantillasEmailTest {

    private final PlantillasEmail plantillas = new PlantillasEmail("Estudio Sonrisa", "https://app.example.test");

    @Test
    void elHtmlEscapaYElTextoPlanoNo() {
        ContenidoEmail c = plantillas.render(TipoNotificacion.RESERVA_CONFIRMADA, Map.of("nombre", "<b>Ana</b>"), "Consultorio Prueba");

        assertThat(c.html()).contains("&lt;b&gt;Ana&lt;/b&gt;").doesNotContain("<b>Ana</b>");
        assertThat(c.texto()).contains("<b>Ana</b>").doesNotContain("&lt;");
    }

    @Test
    void inyectaConsultorioYMarca() {
        // La plantilla de prueba que mostraba baseUrl era un reemplazo de C-05 y se retiró con la real (C-15).
        ContenidoEmail c = plantillas.render(TipoNotificacion.RECORDATORIO, Map.of("nombre", "Luis"), "Consultorio Prueba");

        assertThat(c.html()).contains("Consultorio Prueba vía Estudio Sonrisa");
        assertThat(c.texto()).contains("Consultorio Prueba vía Estudio Sonrisa");
    }

    @Test
    void sinConsultorioElPieEsSoloLaMarca() {
        ContenidoEmail c = plantillas.render(TipoNotificacion.VERIFICACION_EMAIL, Map.of("nombre", "Luis"), null);

        assertThat(c.html()).contains("Estudio Sonrisa").doesNotContain("vía");
    }

    @Test
    void elPieIncluyeLaLeyendaDeHerramientaDeTurnos() {
        ContenidoEmail c = plantillas.render(TipoNotificacion.RESERVA_CONFIRMADA, Map.of("nombre", "Ana"), "Consultorio Prueba");

        assertThat(c.html()).contains("herramienta de turnos");
    }

    @Test
    void elLayoutNoTieneImagenesRemotas() throws IOException {
        String layout = new String(new ClassPathResource("templates/email/_layout.html").getInputStream().readAllBytes(),
                StandardCharsets.UTF_8);

        assertThat(layout).isNotBlank().doesNotContain("<img src=\"http");
    }

    /** C-12: las tres plantillas del turno muestran los datos y el link, en HTML y en texto. */
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(value = TipoNotificacion.class,
            names = { "RESERVA_CONFIRMADA", "TURNO_CANCELADO", "TURNO_REPROGRAMADO" })
    void plantillasDelTurnoMuestranDatosYLink(TipoNotificacion tipo) {
        Map<String, Object> payload = Map.of("nombre", "Ana", "prestacion", "Consulta", "fecha", "martes 1 de diciembre",
                "hora", "10:00", "direccion", "Calle Ficticia 123", "link", "https://app.example.test/t/abc");

        ContenidoEmail c = plantillas.render(tipo, payload, "Consultorio Prueba");

        for (String salida : new String[] { c.html(), c.texto() }) {
            assertThat(salida).contains("Ana", "Consulta", "martes 1 de diciembre", "10:00", "https://app.example.test/t/abc",
                    "Consultorio Prueba");
        }
    }

    /** C-15: el recordatorio muestra los datos, el link y hasta cuándo se puede cancelar, sin imágenes remotas. */
    @Test
    void elRecordatorioMuestraDatosLinkYLimiteDeCancelacion() {
        Map<String, Object> payload = Map.of("nombre", "Ana", "prestacion", "Consulta", "fecha", "martes 1 de diciembre",
                "hora", "10:00", "direccion", "Calle Ficticia 123", "link", "https://app.example.test/t/abc",
                "limiteFecha", "lunes 30 de noviembre", "limiteHora", "10:00");

        ContenidoEmail c = plantillas.render(TipoNotificacion.RECORDATORIO, payload, "Consultorio Prueba");

        for (String salida : new String[] { c.html(), c.texto() }) {
            assertThat(salida).contains("Ana", "Consulta", "martes 1 de diciembre", "10:00", "Calle Ficticia 123",
                    "https://app.example.test/t/abc", "lunes 30 de noviembre", "Consultorio Prueba");
        }
        assertThat(c.texto()).contains("hasta el lunes 30 de noviembre a las 10:00");
        assertThat(c.html()).doesNotContain("<img src=\"http");
        assertThat(plantillas.existen(TipoNotificacion.RECORDATORIO)).isTrue();
    }

    /** C-17: oferta e inscripción de lista de espera muestran sus datos y el link de baja, sin DNI. */
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.EnumSource(value = TipoNotificacion.class, names = { "OFERTA_HUECO", "INSCRIPCION_ESPERA" })
    void plantillasDeListaDeEsperaMuestranDatosYLinkDeBaja(TipoNotificacion tipo) {
        Map<String, Object> payload = Map.of("nombre", "Ana", "prestacion", "Consulta", "fecha", "martes 1 de diciembre",
                "hora", "10:00", "fechaDesde", "2 de diciembre", "fechaHasta", "20 de diciembre", "direccion", "Calle Ficticia 123",
                "link", "https://app.example.test/o/abc", "linkBaja", "https://app.example.test/lista-espera/baja/xyz");

        ContenidoEmail c = plantillas.render(tipo, payload, "Consultorio Prueba");

        for (String salida : new String[] { c.html(), c.texto() }) {
            assertThat(salida).contains("Ana", "Consulta", "https://app.example.test/lista-espera/baja/xyz", "Consultorio Prueba")
                    .doesNotContain("30111222");
        }
        if (tipo == TipoNotificacion.OFERTA_HUECO) {
            for (String salida : new String[] { c.html(), c.texto() }) {
                assertThat(salida).contains("martes 1 de diciembre", "10:00", "Calle Ficticia 123", "https://app.example.test/o/abc");
            }
        }
    }

    @Test
    void inscripcionSinPrestacionNoMuestraLaFraseDePrestacion() {
        ContenidoEmail c = plantillas.render(TipoNotificacion.INSCRIPCION_ESPERA, Map.of("nombre", "Ana", "fechaDesde", "2 de diciembre",
                "fechaHasta", "20 de diciembre", "linkBaja", "https://app.example.test/lista-espera/baja/xyz"), "Consultorio Prueba");

        assertThat(c.texto()).contains("20 de diciembre, te lo ofrecemos").doesNotContain(" para ");
    }

    @Test
    void tipoSinPlantillaFalla() {
        assertThatThrownBy(() -> plantillas.render(TipoNotificacion.OFERTA_TOMADA, Map.of(), null))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("OFERTA_TOMADA");
    }
}
