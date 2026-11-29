package ar.turnos.consultorio;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/consultorio/horarios")
class HorarioController {

    private final HorarioService servicio;

    HorarioController(HorarioService servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ODONTOLOGO','RECEPCION')")
    List<FranjaResponse> listar() {
        return servicio.listar();
    }

    @PutMapping
    @PreAuthorize("hasRole('ODONTOLOGO')")
    List<FranjaResponse> reemplazar(@RequestBody List<@Valid FranjaRequest> franjas) {
        return servicio.reemplazar(franjas);
    }
}
