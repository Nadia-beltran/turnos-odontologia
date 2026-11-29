package ar.turnos.turnos;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

/** Agenda y turnos del consultorio de la sesión (spec clinic-agenda). */
@RestController
@PreAuthorize("hasAnyRole('ODONTOLOGO','RECEPCION')")
class AgendaController {

    private final AgendaService servicio;

    AgendaController(AgendaService servicio) {
        this.servicio = servicio;
    }

    @GetMapping("/api/agenda")
    List<TurnoResponse> agenda(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        return servicio.agenda(desde, hasta);
    }

    @PostMapping("/api/turnos")
    @ResponseStatus(HttpStatus.CREATED)
    TurnoResponse crear(@Valid @RequestBody TurnoRequest req) {
        return servicio.crear(req);
    }

    @PostMapping("/api/turnos/{id}/cancelar")
    TurnoResponse cancelar(@PathVariable UUID id) {
        return servicio.cancelar(id);
    }

    @PostMapping("/api/turnos/{id}/reprogramar")
    TurnoResponse reprogramar(@PathVariable UUID id, @Valid @RequestBody ReprogramarRequest req) {
        return servicio.reprogramar(id, req.inicio());
    }

    @PatchMapping("/api/turnos/{id}/estado")
    TurnoResponse estado(@PathVariable UUID id, @Valid @RequestBody EstadoRequest req) {
        return servicio.asistencia(id, req.estado());
    }
}
