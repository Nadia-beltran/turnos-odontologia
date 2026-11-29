package ar.turnos.clinica;

/** Una evolución y si ya fue rectificada por otra posterior. */
public record EvolucionConEstado(EvolucionClinica evolucion, boolean rectificada) {
}
