package ar.turnos.turnos.publico;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import ar.turnos.consultorio.Consultorio;
import ar.turnos.consultorio.ConsultorioRepository;
import ar.turnos.shared.tenancy.TenantContext;
import ar.turnos.turnos.HorarioOcupadoException;
import jakarta.validation.Valid;

/** API pública sin sesión: el consultorio se resuelve solo por el slug de la URL (RN-MT-02, spec online-booking). */
@RestController
@RequestMapping("/api/public/c/{slug}")
class ReservaPublicaController {

    private final ConsultorioRepository consultorios;
    private final ReservaPublicaService servicio;

    ReservaPublicaController(ConsultorioRepository consultorios, ReservaPublicaService servicio) {
        this.consultorios = consultorios;
        this.servicio = servicio;
    }

    @GetMapping
    ConsultorioPublicoResponse consultorio(@PathVariable String slug) {
        return enConsultorio(slug, servicio::consultorio);
    }

    @GetMapping("/prestaciones")
    List<PrestacionPublicaResponse> prestaciones(@PathVariable String slug) {
        return enConsultorio(slug, c -> servicio.prestaciones());
    }

    @GetMapping("/disponibilidad")
    List<OffsetDateTime> disponibilidad(@PathVariable String slug, @RequestParam("prestacion") UUID prestacion,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        if (!ReglasReserva.rangoValido(desde, hasta)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "El rango debe ir de desde a hasta, con " + ReglasReserva.MAX_DIAS_RANGO + " días como máximo.");
        }
        return enConsultorio(slug, c -> servicio.disponibilidad(c, prestacion, desde, hasta));
    }

    @PostMapping("/reservas")
    @ResponseStatus(HttpStatus.CREATED)
    ReservaResponse reservar(@PathVariable String slug, @Valid @RequestBody ReservaRequest req) {
        try {
            return enConsultorio(slug, c -> servicio.reservar(c, req));
        } catch (HorarioNoDisponibleException | HorarioOcupadoException e) {
            // La transacción de la reserva ya se revirtió: las alternativas se calculan en otra, de solo lectura.
            // Se resuelve acá y no en TurnosExceptionHandler, que respondería con sobreturnoPosible (no aplica al paciente).
            throw new HorarioNoDisponibleException(enConsultorio(slug,
                    c -> servicio.alternativas(c, req.prestacionId(), req.inicio().toInstant())));
        }
    }

    /** Resuelve el consultorio por slug (único dato que elige el tenant) y corre el bloque ya dentro de su contexto. */
    private <T> T enConsultorio(String slug, Function<Consultorio, T> bloque) {
        Consultorio c = TenantContext.comoSistema(() -> consultorios.findBySlug(slug))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "El consultorio no existe."));
        return TenantContext.ejecutarCon(c.getId(), () -> bloque.apply(c));
    }
}
