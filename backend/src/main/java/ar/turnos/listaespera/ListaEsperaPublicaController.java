package ar.turnos.listaespera;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import ar.turnos.consultorio.Consultorio;
import ar.turnos.consultorio.ConsultorioRepository;
import ar.turnos.shared.tenancy.TenantContext;
import jakarta.validation.Valid;

/** Inscripción y baja públicas, sin sesión: el consultorio sale del slug o del token (RN-MT-02). */
@RestController
@RequestMapping("/api/public")
class ListaEsperaPublicaController {

    private final ConsultorioRepository consultorios;
    private final ListaEsperaService servicio;

    ListaEsperaPublicaController(ConsultorioRepository consultorios, ListaEsperaService servicio) {
        this.consultorios = consultorios;
        this.servicio = servicio;
    }

    @PostMapping("/c/{slug}/lista-espera")
    @ResponseStatus(HttpStatus.CREATED)
    InscripcionResponse inscribir(@PathVariable String slug, @Valid @RequestBody InscripcionRequest req) {
        Consultorio c = TenantContext.comoSistema(() -> consultorios.findBySlug(slug))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "El consultorio no existe."));
        return TenantContext.ejecutarCon(c.getId(), () -> servicio.inscribir(c, req));
    }

    @PostMapping("/lista-espera/baja/{token}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void baja(@PathVariable String token) {
        servicio.bajaPorToken(token);
    }
}
