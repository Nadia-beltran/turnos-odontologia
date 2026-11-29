package ar.turnos.turnos;

import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** {@code GET /api/pacientes/{id}} vive acá porque necesita los turnos y {@code turnos} ya depende de {@code pacientes} (design D6). */
@RestController
@PreAuthorize("hasAnyRole('ODONTOLOGO','RECEPCION')")
class FichaPacienteController {

    private final AgendaService servicio;

    FichaPacienteController(AgendaService servicio) {
        this.servicio = servicio;
    }

    @GetMapping("/api/pacientes/{id}")
    FichaPacienteResponse ficha(@PathVariable UUID id) {
        return servicio.ficha(id);
    }
}
