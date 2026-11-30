package ar.turnos.turnos.gestion;

import java.time.Instant;

import ar.turnos.turnos.TurnoEstado;
import ar.turnos.turnos.VentanaGestion;

/** Qué puede hacer el paciente con su turno ahora mismo (C-15 D3). */
public record AccionesPermitidas(boolean confirmar, boolean cancelar, boolean reprogramar) {

    static AccionesPermitidas de(TurnoEstado estado, Instant inicio, Instant ahora) {
        boolean gestionable = (estado == TurnoEstado.RESERVADO || estado == TurnoEstado.CONFIRMADO) && ahora.isBefore(inicio);
        boolean enPlazo = gestionable && VentanaGestion.permiteModificar(inicio, ahora);
        return new AccionesPermitidas(gestionable, enPlazo, enPlazo);
    }
}
