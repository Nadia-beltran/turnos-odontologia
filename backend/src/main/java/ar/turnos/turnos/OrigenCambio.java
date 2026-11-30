package ar.turnos.turnos;

/** Por qué canal se cambió el turno; se guarda en el {@code detalle} de la auditoría (C-15 D11). Nunca lleva el token. */
public enum OrigenCambio {
    PANEL, LINK_PACIENTE
}
