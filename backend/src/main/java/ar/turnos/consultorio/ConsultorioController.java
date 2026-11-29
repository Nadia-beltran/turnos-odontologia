package ar.turnos.consultorio;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/consultorio")
class ConsultorioController {

    private final ConsultorioService servicio;

    ConsultorioController(ConsultorioService servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ODONTOLOGO','RECEPCION')")
    ConsultorioResponse obtener() {
        return servicio.obtener();
    }

    @PutMapping
    @PreAuthorize("hasRole('ODONTOLOGO')")
    ConsultorioResponse actualizar(@Valid @RequestBody ConsultorioRequest req) {
        return servicio.actualizar(req);
    }
}
