package ar.turnos.pacientes;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import jakarta.validation.Valid;

/** Búsqueda, alta y edición de pacientes (spec patient-registry). La ficha con turnos está en {@code turnos}. */
@RestController
@RequestMapping("/api/pacientes")
@PreAuthorize("hasAnyRole('ODONTOLOGO','RECEPCION')")
class PacienteController {

    private final PacienteService servicio;

    PacienteController(PacienteService servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    List<PacienteResponse> buscar(@RequestParam(required = false) String q) {
        if (q == null || q.strip().length() < 2) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La búsqueda necesita al menos 2 caracteres.");
        }
        return servicio.buscar(q.strip()).stream().map(PacienteResponse::de).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    PacienteResponse alta(@Valid @RequestBody PacienteRequest r) {
        return PacienteResponse.de(servicio.alta(r.dni(), r.nombre(), r.apellido(), r.email(), r.telefono(), r.fechaNacimiento()));
    }

    @PutMapping("/{id}")
    PacienteResponse actualizar(@PathVariable UUID id, @Valid @RequestBody ContactoRequest r) {
        return PacienteResponse.de(
                servicio.actualizarContacto(id, r.nombre(), r.apellido(), r.email(), r.telefono(), r.fechaNacimiento()));
    }
}
