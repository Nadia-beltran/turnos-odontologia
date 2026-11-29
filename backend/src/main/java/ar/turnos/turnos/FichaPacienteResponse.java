package ar.turnos.turnos;

import java.util.List;

import ar.turnos.pacientes.PacienteResponse;

/** Ficha de contacto: datos del paciente, sus turnos (del más reciente al más antiguo) y el contador de ausencias (RN-AS-03). */
public record FichaPacienteResponse(PacienteResponse paciente, long ausencias, List<TurnoResponse> turnos) {
}
