package ar.turnos.consultorio;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import ar.turnos.auth.UsuarioSesion;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/bloqueos")
@PreAuthorize("hasAnyRole('ODONTOLOGO','RECEPCION')")
class BloqueoController {

    private final BloqueoService servicio;

    BloqueoController(BloqueoService servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    List<BloqueoResponse> listar() {
        return servicio.listar();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    BloqueoCreadoResponse crear(@Valid @RequestBody BloqueoRequest req, @AuthenticationPrincipal UsuarioSesion sesion) {
        return servicio.crear(req, sesion.usuarioId());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void eliminar(@PathVariable UUID id) {
        servicio.eliminar(id);
    }
}
