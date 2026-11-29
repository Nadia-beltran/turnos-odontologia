package ar.turnos.consultorio;

import java.time.LocalTime;

/** Franja del horario semanal. También es el estado previo que se guarda en la auditoría. */
public record FranjaResponse(int diaSemana, LocalTime horaInicio, LocalTime horaFin) {

    static FranjaResponse de(HorarioAtencion h) {
        return new FranjaResponse(h.getDiaSemana(), h.getHoraInicio(), h.getHoraFin());
    }
}
