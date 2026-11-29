package ar.turnos.clinica;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

/**
 * Ficha clínica de un paciente (design D7). Solo GET y POST: no hay PUT, PATCH ni DELETE porque la ficha es
 * inalterable (RN-CL-01). Solo {@code ODONTOLOGO}; nada clínico viaja en la ruta ni en query params (RN-SG-06).
 */
@RestController
@RequestMapping("/api/pacientes/{pacienteId}")
@PreAuthorize("hasRole('ODONTOLOGO')")
class FichaClinicaController {

    private final OdontogramaService odontograma;
    private final EvolucionService evoluciones;

    FichaClinicaController(OdontogramaService odontograma, EvolucionService evoluciones) {
        this.odontograma = odontograma;
        this.evoluciones = evoluciones;
    }

    @GetMapping("/odontograma")
    OdontogramaResponse odontograma(@PathVariable UUID pacienteId) {
        return OdontogramaResponse.de(odontograma.consultar(pacienteId));
    }

    @PostMapping("/odontograma/registros")
    @ResponseStatus(HttpStatus.CREATED)
    RegistroOdontogramaResponse registrar(@PathVariable UUID pacienteId, @Valid @RequestBody RegistroOdontogramaRequest req) {
        return RegistroOdontogramaResponse.de(odontograma.registrar(pacienteId, req.pieza(), req.cara(), req.estado(),
                req.situacion(), req.nota(), req.reemplazaId()));
    }

    @GetMapping("/evoluciones")
    List<EvolucionResponse> evoluciones(@PathVariable UUID pacienteId) {
        return evoluciones.listar(pacienteId).stream().map(x -> EvolucionResponse.de(x.evolucion(), x.rectificada())).toList();
    }

    @PostMapping("/evoluciones")
    @ResponseStatus(HttpStatus.CREATED)
    EvolucionResponse registrar(@PathVariable UUID pacienteId, @Valid @RequestBody EvolucionRequest req) {
        return EvolucionResponse.de(evoluciones.registrar(pacienteId, req.texto(), req.turnoId(), req.rectificaId()), false);
    }
}
