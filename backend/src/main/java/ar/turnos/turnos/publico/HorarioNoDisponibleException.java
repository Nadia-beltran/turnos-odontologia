package ar.turnos.turnos.publico;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;

/** El horario pedido ya no está disponible (RN-RE-05). Lleva horarios alternativos que completa el controller. */
class HorarioNoDisponibleException extends ReservaRechazadaException {

    HorarioNoDisponibleException() {
        this(List.of());
    }

    HorarioNoDisponibleException(List<OffsetDateTime> alternativas) {
        super(HttpStatus.CONFLICT, "/problems/horario-ocupado", "El horario ya no está disponible.",
                Map.of("alternativas", alternativas));
    }
}
