package ar.turnos.turnos;

public class HorarioOcupadoException extends RuntimeException {

    public HorarioOcupadoException() {
        super("El horario ya está ocupado por otro turno del sillón.");
    }
}
