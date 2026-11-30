package ar.turnos.notificaciones;

public enum EstadoNotificacion {
    PENDIENTE, ENVIADA, FALLIDA,
    /** No se envía ni se reintenta: el turno dejó de estar activo (C-15). No cuenta como fallida ni para la cuota. */
    DESCARTADA
}
