package ar.turnos.turnos.gestion;

import java.net.URI;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import ar.turnos.turnos.HorarioOcupadoException;

/**
 * Errores de la gestión por token en Problem Details. Va antes que {@code TurnosExceptionHandler}: el horario ocupado acá
 * no ofrece sobreturno (no aplica al paciente) y el link no válido lleva el contacto del consultorio.
 */
@RestControllerAdvice(assignableTypes = GestionTurnoController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
class GestionTurnoExceptionHandler {

    /** 404 para los tres motivos: el frontend maneja un solo caso y {@code motivo} los distingue (D2). */
    @ExceptionHandler(LinkNoValidoException.class)
    ResponseEntity<ProblemDetail> linkNoValido(LinkNoValidoException e) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
        p.setType(URI.create("/problems/link-no-valido"));
        p.setProperty("motivo", e.motivo().name());
        if (e.contacto() != null) {
            p.setProperty("contacto", e.contacto());
        }
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(p);
    }

    @ExceptionHandler(GestionRechazadaException.class)
    ResponseEntity<ProblemDetail> rechazada(GestionRechazadaException e) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
        p.setType(URI.create(e.tipo()));
        p.setProperty("contacto", e.contacto());
        return ResponseEntity.status(HttpStatus.CONFLICT).body(p);
    }

    @ExceptionHandler(HorarioOcupadoException.class)
    ResponseEntity<ProblemDetail> horarioOcupado(HorarioOcupadoException e) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
        p.setType(URI.create("/problems/horario-ocupado"));
        return ResponseEntity.status(HttpStatus.CONFLICT).body(p);
    }
}
