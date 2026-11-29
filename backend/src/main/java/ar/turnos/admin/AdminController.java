package ar.turnos.admin;

import java.util.List;
import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN_SAAS')")
class AdminController {

    private final AdminConsultorioService servicio;

    AdminController(AdminConsultorioService servicio) {
        this.servicio = servicio;
    }

    @GetMapping("/consultorios")
    List<ConsultorioAdminResponse> listar() {
        return servicio.listar();
    }

    @PatchMapping("/consultorios/{id}")
    ConsultorioAdminResponse actualizar(@PathVariable UUID id, @Valid @RequestBody ActualizarConsultorioRequest req) {
        return servicio.actualizar(id, req);
    }

    @GetMapping("/metricas")
    MetricasResponse metricas() {
        return servicio.metricas();
    }
}
