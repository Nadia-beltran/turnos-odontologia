package ar.turnos.admin;

import com.fasterxml.jackson.annotation.JsonIgnore;

import ar.turnos.consultorio.PlanConsultorio;
import jakarta.validation.constraints.AssertTrue;

/** Cambio de plan y/o estado de un consultorio; al menos uno. */
public record ActualizarConsultorioRequest(PlanConsultorio plan, EstadoAdministrable estado) {

    @JsonIgnore
    @AssertTrue(message = "Indicá el plan o el estado")
    boolean isAlgunCambio() {
        return plan != null || estado != null;
    }
}
