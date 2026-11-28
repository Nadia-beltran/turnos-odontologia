package ar.turnos.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.Test;

import ar.turnos.notificaciones.ContenidoEmail;
import ar.turnos.notificaciones.PlantillasEmail;
import ar.turnos.notificaciones.TipoNotificacion;

/** Plantillas reales de C-06 (verificación y recuperación), renderizadas con un link ficticio. */
class PlantillasAuthTest {

    private static final String LINK = "https://app.example.test/verificar-email?token=abc123";

    private final PlantillasEmail plantillas = new PlantillasEmail("Estudio Sonrisa", "https://app.example.test");

    @Test
    void verificacionIncluyeElLinkEnHtmlYTexto() {
        ContenidoEmail c = plantillas.render(TipoNotificacion.VERIFICACION_EMAIL,
                Map.of("nombre", "Ana Ficticia", "link", LINK), null);

        assertThat(c.html()).contains("href=\"" + LINK + "\"").contains("Ana Ficticia").contains("48 horas");
        assertThat(c.texto()).contains(LINK).contains("Ana Ficticia");
    }

    @Test
    void recuperacionIncluyeElLinkEnHtmlYTexto() {
        ContenidoEmail c = plantillas.render(TipoNotificacion.RECUPERACION_CONTRASENA,
                Map.of("nombre", "Ana Ficticia", "link", LINK), "Consultorio Prueba");

        assertThat(c.html()).contains("href=\"" + LINK + "\"").contains("1 hora").contains("Consultorio Prueba");
        assertThat(c.texto()).contains(LINK);
    }

    @Test
    void elHtmlEscapaElNombre() {
        ContenidoEmail c = plantillas.render(TipoNotificacion.VERIFICACION_EMAIL,
                Map.of("nombre", "<b>Ana</b>", "link", LINK), null);

        assertThat(c.html()).contains("&lt;b&gt;Ana&lt;/b&gt;").doesNotContain("<b>Ana</b>");
    }
}
