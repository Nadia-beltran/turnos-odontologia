package ar.turnos.turnos;

import java.time.Duration;
import java.time.Instant;

/**
 * Plazo para cancelar o reprogramar (RN-TU-03, C-15 D3): solo si faltan <b>más</b> de 24 h. Se compara en {@link Instant}
 * (UTC); la zona del consultorio solo afecta cómo se muestra el límite.
 */
public final class VentanaGestion {

    public static final Duration ANTICIPACION = Duration.ofHours(24);

    private VentanaGestion() {
    }

    public static boolean permiteModificar(Instant inicio, Instant ahora) {
        return ahora.isBefore(inicio.minus(ANTICIPACION));
    }
}
