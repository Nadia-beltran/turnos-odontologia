package ar.turnos.turnos;

public class HorarioOcupadoException extends RuntimeException {

    private final boolean sobreturnoPosible;

    public HorarioOcupadoException() {
        this(false);
    }

    /** @param sobreturnoPosible el consultorio puede reintentar la misma alta como sobreturno (RN-AG-02) */
    public HorarioOcupadoException(boolean sobreturnoPosible) {
        super("El horario ya está ocupado por otro turno del sillón.");
        this.sobreturnoPosible = sobreturnoPosible;
    }

    public boolean isSobreturnoPosible() {
        return sobreturnoPosible;
    }
}
