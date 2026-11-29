package ar.turnos.admin;

import java.time.Instant;
import java.util.UUID;

import ar.turnos.consultorio.EstadoConsultorio;
import ar.turnos.consultorio.PlanConsultorio;

/** Solo datos del consultorio (RN-SG-03); lo vigila {@code AdminFronteraTest}. */
public record ConsultorioAdminResponse(UUID id, String nombre, String slug, String emailContacto, PlanConsultorio plan,
        EstadoConsultorio estado, Instant creadoEn) {
}
