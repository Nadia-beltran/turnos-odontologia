package ar.turnos.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

/** Spec email-notifications (C-15): solo una PENDIENTE se puede descartar. */
class NotificacionDescartarTest {

    private Notificacion pendiente() {
        return new Notificacion(TipoNotificacion.RECORDATORIO, "p@example.test", "{}", Instant.now(), null, UUID.randomUUID());
    }

    @Test
    void pendienteSeDescarta() {
        Notificacion n = pendiente();
        n.descartar();
        assertThat(n.getEstado()).isEqualTo(EstadoNotificacion.DESCARTADA);
        assertThat(n.getEnviadaAt()).isNull();
    }

    @Test
    void enviadaNoSeDescarta() {
        Notificacion n = pendiente();
        n.marcarEnviada(Instant.now());
        assertThatThrownBy(n::descartar).isInstanceOf(IllegalStateException.class);
        assertThat(n.getEstado()).isEqualTo(EstadoNotificacion.ENVIADA);
    }

    @Test
    void fallidaYDescartadaNoSeDescartan() {
        Notificacion fallida = pendiente();
        fallida.registrarFallo("error", null);
        assertThatThrownBy(fallida::descartar).isInstanceOf(IllegalStateException.class);

        Notificacion descartada = pendiente();
        descartada.descartar();
        assertThatThrownBy(descartada::descartar).isInstanceOf(IllegalStateException.class);
    }
}
