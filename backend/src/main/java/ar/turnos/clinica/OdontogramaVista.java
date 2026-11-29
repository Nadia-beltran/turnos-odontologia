package ar.turnos.clinica;

import java.util.List;

/** Estado vigente (derivado) e historial completo del odontograma de un paciente. */
public record OdontogramaVista(List<OdontogramaRegistro> vigente, List<OdontogramaRegistro> historial) {
}
