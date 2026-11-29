package ar.turnos.consultorio;

import java.util.UUID;

/** Prestación del catálogo. También es el estado que se guarda en la auditoría. */
public record PrestacionResponse(UUID id, String nombre, int duracionMin, boolean reservableOnline, boolean activa) {

    static PrestacionResponse de(Prestacion p) {
        return new PrestacionResponse(p.getId(), p.getNombre(), p.getDuracionMin(), p.isReservableOnline(), p.isActiva());
    }
}
