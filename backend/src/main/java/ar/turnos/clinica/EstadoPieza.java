package ar.turnos.clinica;

/**
 * Estados de una pieza o cara. CATÁLOGO PROVISORIO: PA-05 sigue abierta y la decide el odontólogo de referencia.
 * Cambiarlo exige una migración nueva que ajuste el {@code CHECK} de {@code V9}; cerrar PA-05 antes de cargar datos reales.
 */
public enum EstadoPieza {
    SANO, CARIES, OBTURADO, AUSENTE, EXTRACCION_INDICADA, CORONA, ENDODONCIA, IMPLANTE, SELLADOR
}
