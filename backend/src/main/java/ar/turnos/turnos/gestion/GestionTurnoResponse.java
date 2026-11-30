package ar.turnos.turnos.gestion;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Lo que ve el paciente con su link (C-15). Nunca DNI, datos clínicos, identificadores del paciente ni el token (RN-SG-06).
 * {@code prestacionId} y {@code slug} le alcanzan a C-16 para pedir la disponibilidad pública al reprogramar.
 */
public record GestionTurnoResponse(String estado, OffsetDateTime inicio, OffsetDateTime fin, UUID prestacionId,
        String prestacion, OffsetDateTime limiteCancelacion, ConsultorioContacto consultorio, AccionesPermitidas acciones) {

    public record ConsultorioContacto(String nombre, String direccion, String telefono, String email, String zonaHoraria,
            String slug) {
    }
}
