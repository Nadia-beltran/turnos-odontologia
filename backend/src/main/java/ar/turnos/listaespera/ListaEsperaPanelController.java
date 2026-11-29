package ar.turnos.listaespera;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import ar.turnos.consultorio.ConsultorioRepository;
import ar.turnos.shared.tenancy.TenantContext;

/** Lista de espera del consultorio de la sesión (US-053, C-17 D9). */
@RestController
@RequestMapping("/api/lista-espera")
@PreAuthorize("hasAnyRole('ODONTOLOGO','RECEPCION')")
class ListaEsperaPanelController {

    /** Inscripciones activas y ofertas desde el inicio del día local de hoy (P7). */
    record PanelResponse(List<InscripcionPanel> inscripciones, List<OfertaPanel> ofertas) {
    }

    private final InscripcionEsperaRepository inscripciones;
    private final OfertaHuecoRepository ofertas;
    private final ConsultorioRepository consultorios;
    private final ListaEsperaService servicio;
    private final Clock clock;

    ListaEsperaPanelController(InscripcionEsperaRepository inscripciones, OfertaHuecoRepository ofertas,
            ConsultorioRepository consultorios, ListaEsperaService servicio, Clock clock) {
        this.inscripciones = inscripciones;
        this.ofertas = ofertas;
        this.consultorios = consultorios;
        this.servicio = servicio;
        this.clock = clock;
    }

    @GetMapping
    @Transactional(readOnly = true)
    PanelResponse listar() {
        ZoneId zona = ZoneId.of(consultorios.findById(TenantContext.requerido()).orElseThrow().getZonaHoraria());
        Instant desde = ReglasListaEspera.hoy(clock.instant(), zona).atStartOfDay(zona).toInstant();
        return new PanelResponse(inscripciones.activasParaElPanel(), ofertas.desdeParaElPanel(desde));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void baja(@PathVariable UUID id) {
        servicio.bajaDelPanel(id);
    }
}
