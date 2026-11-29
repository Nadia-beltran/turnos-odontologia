package ar.turnos.listaespera;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import ar.turnos.listaespera.OfertaPublicaService.AceptacionResponse;
import ar.turnos.listaespera.OfertaPublicaService.OfertaResponse;

/** Consulta y aceptación públicas de una oferta, sin sesión: el token resuelve el consultorio (RN-MT-02). */
@RestController
@RequestMapping("/api/public/ofertas/{token}")
class OfertaPublicaController {

    private final OfertaPublicaService servicio;

    OfertaPublicaController(OfertaPublicaService servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    OfertaResponse consultar(@PathVariable String token) {
        return servicio.consultar(token);
    }

    @PostMapping("/aceptar")
    AceptacionResponse aceptar(@PathVariable String token) {
        return servicio.aceptar(token);
    }
}
