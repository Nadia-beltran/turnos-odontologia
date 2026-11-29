package ar.turnos.turnos.publico;

import java.net.URI;
import java.util.List;
import java.util.Map;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import ar.turnos.pacientes.DniInvalidoException;

/** Errores de la reserva pública en Problem Details. Va antes que {@code TurnosExceptionHandler}. */
@RestControllerAdvice(assignableTypes = ReservaPublicaController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
class ReservaPublicaExceptionHandler {

    @ExceptionHandler(ReservaRechazadaException.class)
    ResponseEntity<ProblemDetail> rechazada(ReservaRechazadaException e) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(e.status(), e.getMessage());
        p.setType(URI.create(e.tipo()));
        e.propiedades().forEach(p::setProperty);
        return ResponseEntity.status(e.status()).body(p);
    }

    /** Mismo formato que la validación de campos (spec api-errors): el DNI se valida al normalizarlo. */
    @ExceptionHandler(DniInvalidoException.class)
    ResponseEntity<ProblemDetail> dniInvalido(DniInvalidoException e) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "La solicitud tiene campos inválidos.");
        p.setType(URI.create("about:blank"));
        p.setProperty("errors", List.of(Map.of("field", "dni", "message", e.getMessage())));
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(p);
    }
}
