package ar.turnos.consultorio;

import java.time.Instant;
import java.util.UUID;

/** Turno activo que se superpone con un bloqueo. Sin datos clínicos ni de contacto (RN-SG-06). */
public record TurnoAfectado(UUID id, Instant inicio, String paciente, String prestacion) {
}
